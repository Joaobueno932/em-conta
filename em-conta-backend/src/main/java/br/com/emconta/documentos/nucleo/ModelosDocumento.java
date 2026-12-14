package br.com.emconta.documentos.nucleo;

import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Modelos de documento e suas versões (RN-CON-07/08). Um modelo novo nasce com o rascunho v1 em branco. Editar a
 * versão disponível abre o rascunho seguinte a partir dela; disponibilizar torna o rascunho a versão disponível e
 * guarda a anterior, sem alterar documentos já emitidos. Só se disponibiliza rascunho sem campo desconhecido e com
 * algum texto. Nenhum texto oficial é criado pelo sistema.
 */
@Service
public class ModelosDocumento {

    public enum Tipo {
        ADESAO,
        ADITIVO,
        CANCELAMENTO,
        /** Texto do e-mail de aviso de inadimplência (o primeiro título vira o assunto). Não vira contrato. */
        AVISO_INADIMPLENCIA
    }

    /** Qual aviso da régua de inadimplência o modelo "Aviso de inadimplência" é (o contato registrado leva o tipo). */
    public enum TipoAviso {
        COBRANCA_DIARIA,
        AVISO_PROTESTO,
        AVISO_NEGATIVACAO,
        AVISO_RESCISAO,
        AVISO_JUDICIALIZACAO
    }

    public enum Situacao {
        RASCUNHO,
        DISPONIVEL,
        ANTERIOR
    }

    /** Filtro de situação da lista: modelos com versão disponível, com rascunho ou sem versão disponível. */
    public enum FiltroSituacao {
        DISPONIVEL,
        RASCUNHO,
        SEM_DISPONIVEL
    }

    public record Resumo(
            long id,
            String nome,
            Tipo tipo,
            TipoAviso tipoAviso,
            Integer versaoDisponivel,
            Integer versaoRascunho,
            Instant atualizadoEm,
            long atualizadoPor,
            long versao) {}

    public record Versao(
            long id,
            int numero,
            Situacao situacao,
            List<Bloco> blocos,
            String nota,
            Instant atualizadoEm,
            long atualizadoPor,
            Instant disponibilizadoEm,
            Long disponibilizadoPor,
            long versao) {}

    public record Modelo(Resumo resumo, List<Versao> versoes) {}

    private static final TypeReference<List<Bloco>> LISTA_BLOCOS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    ModelosDocumento(JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<Resumo> listar(String busca, Tipo tipo, FiltroSituacao situacao, int pagina, int tamanho) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        String termo = busca == null ? null : chave(busca);
        if (termo != null && !termo.isBlank()) {
            condicoes.add("m.chave_nome like :termo");
            params.put(
                    "termo", "%" + termo.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        if (tipo != null) {
            condicoes.add("m.tipo = :tipo");
            params.put("tipo", tipo.name());
        }
        if (situacao != null) {
            condicoes.add(
                    switch (situacao) {
                        case DISPONIVEL -> "d.numero is not null";
                        case RASCUNHO -> "r.numero is not null";
                        case SEM_DISPONIVEL -> "d.numero is null";
                    });
        }
        String from = " from modelo_documento m"
                + " left join modelo_documento_versao d on d.modelo_id = m.id and d.situacao = 'DISPONIVEL'"
                + " left join modelo_documento_versao r on r.modelo_id = m.id and r.situacao = 'RASCUNHO'"
                + (condicoes.isEmpty()
                        ? ""
                        : " where "
                                + String.join(" and ", condicoes).replace(" like :termo", " like :termo escape '!'"));
        long total = jdbc.sql("select count(*)" + from)
                .params(params)
                .query(Long.class)
                .single();
        List<Resumo> itens = jdbc.sql("select m.*, d.numero as disponivel, r.numero as rascunho" + from
                        + " order by m.nome, m.id limit :limite offset :deslocamento")
                .params(params)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query((rs, linha) -> resumo(rs))
                .list();
        return new PageImpl<>(itens, PageRequest.of(pagina, tamanho), total);
    }

    @Transactional(readOnly = true)
    public Modelo modelo(long id) {
        Resumo resumo = jdbc.sql("select m.*, d.numero as disponivel, r.numero as rascunho from modelo_documento m"
                        + " left join modelo_documento_versao d on d.modelo_id = m.id and d.situacao = 'DISPONIVEL'"
                        + " left join modelo_documento_versao r on r.modelo_id = m.id and r.situacao = 'RASCUNHO'"
                        + " where m.id = :id")
                .param("id", id)
                .query((rs, linha) -> resumo(rs))
                .optional()
                .orElseThrow(ModelosDocumento::modeloNaoEncontrado);
        List<Versao> versoes = jdbc.sql(
                        "select * from modelo_documento_versao where modelo_id = :id order by numero desc")
                .param("id", id)
                .query((rs, linha) -> versao(rs))
                .list();
        return new Modelo(resumo, versoes);
    }

    @Transactional
    public Modelo criar(long autor, String nome, Tipo tipo) {
        return criar(autor, nome, tipo, null);
    }

    /** {@code tipoAviso}: obrigatório no "Aviso de inadimplência" e proibido nos demais tipos. */
    @Transactional
    public Modelo criar(long autor, String nome, Tipo tipo, TipoAviso tipoAviso) {
        String limpo = nome(nome);
        if (tipo == null) {
            throw FalhaDocumento.campoInvalido("tipo", "Escolha o tipo do documento.");
        }
        validarTipoAviso(tipo, tipoAviso);
        Timestamp agora = Timestamp.from(clock.instant());
        try {
            jdbc.sql("insert into modelo_documento (nome, chave_nome, tipo, tipo_aviso, criado_em, criado_por,"
                            + " atualizado_em, atualizado_por) values (:nome, :chave, :tipo, :aviso, :agora, :autor,"
                            + " :agora, :autor)")
                    .param("nome", limpo)
                    .param("chave", chave(limpo))
                    .param("aviso", tipoAviso == null ? null : tipoAviso.name())
                    .param("tipo", tipo.name())
                    .param("agora", agora)
                    .param("autor", autor)
                    .update();
        } catch (DuplicateKeyException e) {
            throw nomeRepetido();
        }
        long id = jdbc.sql("select id from modelo_documento where chave_nome = :chave")
                .param("chave", chave(limpo))
                .query(Long.class)
                .single();
        inserirVersao(id, 1, List.of(new Bloco(Bloco.Tipo.PARAGRAFO, "", null)), autor, agora);
        return modelo(id);
    }

    @Transactional
    public Modelo renomear(long autor, long id, long versao, String nome) {
        return renomear(autor, id, versao, nome, null);
    }

    /** Renomeia; no "Aviso de inadimplência", {@code tipoAviso} (se informado) troca o aviso da régua. */
    @Transactional
    public Modelo renomear(long autor, long id, long versao, String nome, TipoAviso tipoAviso) {
        String limpo = nome(nome);
        travarModelo(id, versao);
        if (tipoAviso != null) {
            validarTipoAviso(modelo(id).resumo().tipo(), tipoAviso);
        }
        try {
            jdbc.sql("update modelo_documento set nome = :nome, chave_nome = :chave, atualizado_em = :agora,"
                            + " tipo_aviso = coalesce(:aviso, tipo_aviso), atualizado_por = :autor,"
                            + " versao = versao + 1 where id = :id")
                    .param("aviso", tipoAviso == null ? null : tipoAviso.name())
                    .param("nome", limpo)
                    .param("chave", chave(limpo))
                    .param("agora", Timestamp.from(clock.instant()))
                    .param("autor", autor)
                    .param("id", id)
                    .update();
        } catch (DuplicateKeyException e) {
            throw nomeRepetido();
        }
        return modelo(id);
    }

    /** Abre o rascunho a partir da versão disponível (ou da mais recente); se já houver, devolve o existente. */
    @Transactional
    public Modelo abrirRascunho(long autor, long id) {
        travarModelo(id, null);
        Modelo atual = modelo(id);
        if (atual.resumo().versaoRascunho() != null) {
            return atual;
        }
        Versao base = atual.versoes().stream()
                .filter(v -> v.situacao() == Situacao.DISPONIVEL)
                .findFirst()
                .orElse(atual.versoes().getFirst());
        int numero = atual.versoes().stream().mapToInt(Versao::numero).max().orElse(0) + 1;
        Timestamp agora = Timestamp.from(clock.instant());
        inserirVersao(id, numero, base.blocos(), autor, agora);
        tocarModelo(id, autor, agora);
        return modelo(id);
    }

    @Transactional
    public Modelo salvarRascunho(long autor, long id, long versao, List<Bloco> blocos) {
        List<Bloco> limpos = Bloco.validar(blocos);
        travarModelo(id, null);
        Versao rascunho = rascunho(id);
        if (rascunho.versao() != versao) {
            throw conflitoConcorrente();
        }
        Timestamp agora = Timestamp.from(clock.instant());
        jdbc.sql("update modelo_documento_versao set conteudo = :conteudo, atualizado_em = :agora,"
                        + " atualizado_por = :autor, versao = versao + 1 where id = :id")
                .param("conteudo", json.writeValueAsString(limpos))
                .param("agora", agora)
                .param("autor", autor)
                .param("id", rascunho.id())
                .update();
        tocarModelo(id, autor, agora);
        return modelo(id);
    }

    /** O rascunho vira a versão disponível; a disponível anterior fica como ANTERIOR, preservada. */
    @Transactional
    public Modelo disponibilizar(long autor, long id, long versao, String nota) {
        travarModelo(id, null);
        Versao rascunho = rascunho(id);
        if (rascunho.versao() != versao) {
            throw conflitoConcorrente();
        }
        Set<String> desconhecidos = Bloco.camposDesconhecidos(rascunho.blocos());
        if (!desconhecidos.isEmpty()) {
            throw FalhaDocumento.regraViolada(
                    "CAMPOS_NAO_RECONHECIDOS",
                    "O rascunho usa campos que não estão no catálogo. Corrija antes de disponibilizar.",
                    Map.of("campos", List.copyOf(desconhecidos)));
        }
        boolean vazio = rascunho.blocos().stream()
                .allMatch(b -> b.tipo() != Bloco.Tipo.UCS
                        && (b.texto() == null || b.texto().isBlank()));
        if (vazio) {
            throw FalhaDocumento.regraViolada("MODELO_VAZIO", "O rascunho não tem texto.", null);
        }
        String notaLimpa = nota == null || nota.isBlank() ? null : nota.strip();
        if (notaLimpa != null && notaLimpa.length() > 300) {
            throw FalhaDocumento.campoInvalido("nota", "Use no máximo 300 caracteres.");
        }
        Timestamp agora = Timestamp.from(clock.instant());
        jdbc.sql("update modelo_documento_versao set situacao = 'ANTERIOR', versao = versao + 1"
                        + " where modelo_id = :id and situacao = 'DISPONIVEL'")
                .param("id", id)
                .update();
        jdbc.sql(
                        "update modelo_documento_versao set situacao = 'DISPONIVEL', nota = :nota, disponibilizado_em = :agora,"
                                + " disponibilizado_por = :autor, versao = versao + 1 where id = :versao")
                .param("nota", notaLimpa)
                .param("agora", agora)
                .param("autor", autor)
                .param("versao", rascunho.id())
                .update();
        tocarModelo(id, autor, agora);
        return modelo(id);
    }

    @Transactional(readOnly = true)
    public Versao versao(long id, int numero) {
        return jdbc.sql("select * from modelo_documento_versao where modelo_id = :id and numero = :numero")
                .param("id", id)
                .param("numero", numero)
                .query((rs, linha) -> versao(rs))
                .optional()
                .orElseThrow(() -> FalhaDocumento.naoEncontrado("VERSAO_NAO_ENCONTRADA", "Versão não encontrada."));
    }

    // ------------------------------------------------------------------ apoio

    private Versao rascunho(long id) {
        return jdbc.sql("select * from modelo_documento_versao where modelo_id = :id and situacao = 'RASCUNHO'")
                .param("id", id)
                .query((rs, linha) -> versao(rs))
                .optional()
                .orElseThrow(() -> FalhaDocumento.conflito(
                        "SEM_RASCUNHO", "O modelo não tem rascunho. Abra um rascunho para editar."));
    }

    private void inserirVersao(long modeloId, int numero, List<Bloco> blocos, long autor, Timestamp agora) {
        jdbc.sql("insert into modelo_documento_versao (modelo_id, numero, situacao, conteudo, criado_em, criado_por,"
                        + " atualizado_em, atualizado_por) values (:modelo, :numero, 'RASCUNHO', :conteudo, :agora,"
                        + " :autor, :agora, :autor)")
                .param("modelo", modeloId)
                .param("numero", numero)
                .param("conteudo", json.writeValueAsString(blocos))
                .param("agora", agora)
                .param("autor", autor)
                .update();
    }

    private void travarModelo(long id, Long versao) {
        long atual = jdbc.sql("select versao from modelo_documento where id = :id for update")
                .param("id", id)
                .query(Long.class)
                .optional()
                .orElseThrow(ModelosDocumento::modeloNaoEncontrado);
        if (versao != null && atual != versao) {
            throw conflitoConcorrente();
        }
    }

    private void tocarModelo(long id, long autor, Timestamp agora) {
        jdbc.sql("update modelo_documento set atualizado_em = :agora, atualizado_por = :autor, versao = versao + 1"
                        + " where id = :id")
                .param("agora", agora)
                .param("autor", autor)
                .param("id", id)
                .update();
    }

    private static void validarTipoAviso(Tipo tipo, TipoAviso tipoAviso) {
        if (tipo == Tipo.AVISO_INADIMPLENCIA && tipoAviso == null) {
            throw FalhaDocumento.campoInvalido("tipoAviso", "Escolha qual aviso da régua este modelo é.");
        }
        if (tipo != Tipo.AVISO_INADIMPLENCIA && tipoAviso != null) {
            throw FalhaDocumento.campoInvalido("tipoAviso", "Só o aviso de inadimplência tem tipo de aviso.");
        }
    }

    private static Resumo resumo(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Resumo(
                rs.getLong("id"),
                rs.getString("nome"),
                Tipo.valueOf(rs.getString("tipo")),
                rs.getString("tipo_aviso") == null ? null : TipoAviso.valueOf(rs.getString("tipo_aviso")),
                (Integer) rs.getObject("disponivel", Integer.class),
                (Integer) rs.getObject("rascunho", Integer.class),
                rs.getTimestamp("atualizado_em").toInstant(),
                rs.getLong("atualizado_por"),
                rs.getLong("versao"));
    }

    private Versao versao(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp disponibilizado = rs.getTimestamp("disponibilizado_em");
        return new Versao(
                rs.getLong("id"),
                rs.getInt("numero"),
                Situacao.valueOf(rs.getString("situacao")),
                json.readValue(rs.getString("conteudo"), LISTA_BLOCOS),
                rs.getString("nota"),
                rs.getTimestamp("atualizado_em").toInstant(),
                rs.getLong("atualizado_por"),
                disponibilizado == null ? null : disponibilizado.toInstant(),
                (Long) rs.getObject("disponibilizado_por", Long.class),
                rs.getLong("versao"));
    }

    private static String nome(String nome) {
        String limpo = nome == null ? "" : nome.strip().replaceAll("\\s+", " ");
        if (limpo.isEmpty()) {
            throw FalhaDocumento.campoInvalido("nome", "Informe o nome do modelo.");
        }
        if (limpo.length() > 150) {
            throw FalhaDocumento.campoInvalido("nome", "Use no máximo 150 caracteres.");
        }
        return limpo;
    }

    static String chave(String nome) {
        return Normalizer.normalize(nome.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private static FalhaDocumento nomeRepetido() {
        return FalhaDocumento.conflito("MODELO_JA_CADASTRADO", "Já existe modelo com esse nome.");
    }

    private static FalhaDocumento conflitoConcorrente() {
        return FalhaDocumento.conflito(
                "CONFLITO_CONCORRENTE", "O modelo foi alterado por outra pessoa. Recarregue e tente novamente.");
    }

    static FalhaDocumento modeloNaoEncontrado() {
        return FalhaDocumento.naoEncontrado("MODELO_NAO_ENCONTRADO", "Modelo não encontrado.");
    }
}

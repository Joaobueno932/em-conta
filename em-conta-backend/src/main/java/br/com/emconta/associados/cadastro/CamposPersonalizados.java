package br.com.emconta.associados.cadastro;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de campos personalizados do cadastro de associados e os valores de cada associado (NA-05, AD-07).
 * Desativar tira o campo do formulário e preserva os valores. Excluir é lógico: o campo sai do catálogo e da
 * ficha, e os valores gravados continuam no banco. O tipo só muda enquanto nenhum associado tem valor no campo.
 */
@Service
public class CamposPersonalizados {

    public static final int TAMANHO_MAXIMO_NOME = 60;
    public static final int TAMANHO_MAXIMO_DESCRICAO = 200;
    public static final int TAMANHO_MAXIMO_TEXTO = 200;
    static final int TAMANHO_MINIMO_NOME = 2;

    private final JdbcClient jdbc;
    private final Clock clock;

    CamposPersonalizados(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Tipos do protótipo: texto curto, data e sim/não. */
    public enum Tipo {
        TEXTO_CURTO,
        DATA,
        SIM_NAO
    }

    public record Campo(
            long id,
            String nome,
            Tipo tipo,
            String descricao,
            boolean obrigatorio,
            boolean ativo,
            int ordem,
            long versao) {}

    public record DadosCampo(String nome, Tipo tipo, String descricao, boolean obrigatorio) {}

    /** Valor de um campo na ficha do associado: texto, data ISO (AAAA-MM-DD) ou SIM/NAO. */
    public record Valor(long campoId, String nome, Tipo tipo, boolean ativo, String valor) {}

    private static final String COLUNAS = "id, nome, tipo, descricao, obrigatorio, ativo, ordem, versao";

    /** Campos não excluídos, ativos e inativos, na ordem do catálogo. */
    @Transactional(readOnly = true)
    public List<Campo> listar() {
        return jdbc.sql("select " + COLUNAS + " from campo_personalizado where excluido_em is null"
                        + " order by ordem, id")
                .query(CamposPersonalizados::campo)
                .list();
    }

    @Transactional
    public Campo criar(long autor, DadosCampo dados) {
        DadosCampo validos = validar(dados);
        Instant agora = clock.instant();
        int ordem = jdbc.sql("select coalesce(max(ordem), 0) + 1 from campo_personalizado")
                .query(Integer.class)
                .single();
        try {
            jdbc.sql("insert into campo_personalizado (nome, tipo, descricao, obrigatorio, ativo, ordem, versao,"
                            + " criado_em, criado_por, atualizado_em, atualizado_por) values (:nome, :tipo,"
                            + " :descricao, :obrigatorio, true, :ordem, 0, :agora, :autor, :agora, :autor)")
                    .param("nome", validos.nome())
                    .param("tipo", validos.tipo().name())
                    .param("descricao", validos.descricao())
                    .param("obrigatorio", validos.obrigatorio())
                    .param("ordem", ordem)
                    .param("agora", Timestamp.from(agora))
                    .param("autor", autor)
                    .update();
        } catch (DuplicateKeyException e) {
            throw nomeEmUso();
        }
        long id = jdbc.sql("select id from campo_personalizado where nome_vigente = :nome")
                .param("nome", validos.nome())
                .query(Long.class)
                .single();
        return obter(id);
    }

    /** Altera nome, descrição, obrigatoriedade e, se ainda não há valores gravados, o tipo. */
    @Transactional
    public Campo alterar(long autor, long id, long versao, DadosCampo dados) {
        Campo atual = travar(id, versao);
        DadosCampo validos = validar(dados);
        if (validos.tipo() != atual.tipo() && temValores(id)) {
            throw FalhaCadastro.conflito(
                    "CAMPO_COM_VALORES", "tipo", "O tipo não pode mudar: já há associados com valor neste campo.");
        }
        try {
            jdbc.sql("update campo_personalizado set nome = :nome, tipo = :tipo, descricao = :descricao,"
                            + " obrigatorio = :obrigatorio, versao = versao + 1, atualizado_em = :agora,"
                            + " atualizado_por = :autor where id = :id")
                    .param("nome", validos.nome())
                    .param("tipo", validos.tipo().name())
                    .param("descricao", validos.descricao())
                    .param("obrigatorio", validos.obrigatorio())
                    .param("agora", Timestamp.from(clock.instant()))
                    .param("autor", autor)
                    .param("id", id)
                    .update();
        } catch (DuplicateKeyException e) {
            throw nomeEmUso();
        }
        return obter(id);
    }

    /** Ativa ou desativa; pedir a situação que já vale não altera nada. */
    @Transactional
    public Campo alterarSituacao(long autor, long id, long versao, boolean ativo) {
        Campo atual = travar(id, versao);
        if (atual.ativo() == ativo) {
            return atual;
        }
        jdbc.sql("update campo_personalizado set ativo = :ativo, versao = versao + 1, atualizado_em = :agora,"
                        + " atualizado_por = :autor where id = :id")
                .param("ativo", ativo)
                .param("agora", Timestamp.from(clock.instant()))
                .param("autor", autor)
                .param("id", id)
                .update();
        return obter(id);
    }

    /** Exclusão lógica: o campo sai do catálogo e da ficha; os valores gravados ficam no banco. */
    @Transactional
    public void excluir(long autor, long id, long versao) {
        travar(id, versao);
        Instant agora = clock.instant();
        jdbc.sql("update campo_personalizado set excluido_em = :agora, ativo = false, versao = versao + 1,"
                        + " atualizado_em = :agora, atualizado_por = :autor where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("id", id)
                .update();
    }

    /**
     * Normaliza os valores informados no cadastro ou na edição: só campos ativos, valor conforme o tipo, vazio
     * ignorado e obrigatórios preenchidos. O erro aponta {@code camposPersonalizados.<id do campo>}.
     */
    Map<Long, String> validarValores(Map<Long, String> informados) {
        Map<Long, Campo> ativos = new LinkedHashMap<>();
        listar().stream().filter(Campo::ativo).forEach(campo -> ativos.put(campo.id(), campo));
        Map<Long, String> valores = new LinkedHashMap<>();
        if (informados != null) {
            informados.forEach((campoId, valor) -> {
                Campo campo = ativos.get(campoId);
                if (campo == null) {
                    throw FalhaCadastro.campoInvalido(
                            chave(campoId), "Campo personalizado indisponível. Recarregue o formulário.");
                }
                String normalizado = normalizar(campo, valor);
                if (normalizado != null) {
                    valores.put(campoId, normalizado);
                }
            });
        }
        for (Campo campo : ativos.values()) {
            if (campo.obrigatorio() && !valores.containsKey(campo.id())) {
                throw FalhaCadastro.campoInvalido(chave(campo.id()), "Informe " + campo.nome() + ".");
            }
        }
        return valores;
    }

    /** Substitui os valores dos campos ativos; os de campos inativos ou excluídos ficam como estão. */
    void gravarValores(long associadoId, Map<Long, String> valores) {
        jdbc.sql("delete v from associado_campo_valor v join campo_personalizado c on c.id = v.campo_id"
                        + " where v.associado_id = :associado and c.ativo = true")
                .param("associado", associadoId)
                .update();
        valores.forEach((campoId, valor) -> jdbc.sql(
                        "insert into associado_campo_valor (associado_id, campo_id, valor) values (:associado, :campo,"
                                + " :valor)")
                .param("associado", associadoId)
                .param("campo", campoId)
                .param("valor", valor)
                .update());
    }

    /** Valores do associado nos campos não excluídos, na ordem do catálogo. */
    List<Valor> doAssociado(long associadoId) {
        return jdbc.sql("select c.id, c.nome, c.tipo, c.ativo, v.valor from associado_campo_valor v"
                        + " join campo_personalizado c on c.id = v.campo_id"
                        + " where v.associado_id = :associado and c.excluido_em is null order by c.ordem, c.id")
                .param("associado", associadoId)
                .query((rs, linha) -> new Valor(
                        rs.getLong("id"),
                        rs.getString("nome"),
                        Tipo.valueOf(rs.getString("tipo")),
                        rs.getBoolean("ativo"),
                        rs.getString("valor")))
                .list();
    }

    /** Valores dos campos ativos, para comparar antes e depois da edição. */
    Map<Long, String> valoresAtivos(long associadoId) {
        Map<Long, String> valores = new LinkedHashMap<>();
        doAssociado(associadoId).stream().filter(Valor::ativo).forEach(v -> valores.put(v.campoId(), v.valor()));
        return valores;
    }

    /** Valores dos campos ativos como o histórico os mostra, em "campoPersonalizado:<nome>". */
    Map<String, String> paraHistorico(Map<Long, String> valores) {
        Map<String, String> exibidos = new LinkedHashMap<>();
        for (Campo campo : listar()) {
            if (campo.ativo()) {
                exibidos.put("campoPersonalizado:" + campo.nome(), exibicao(campo.tipo(), valores.get(campo.id())));
            }
        }
        return exibidos;
    }

    private static String exibicao(Tipo tipo, String valor) {
        if (valor == null) {
            return null;
        }
        return switch (tipo) {
            case SIM_NAO -> "SIM".equals(valor) ? "Sim" : "Não";
            case DATA, TEXTO_CURTO -> valor;
        };
    }

    private Campo obter(long id) {
        return jdbc.sql("select " + COLUNAS + " from campo_personalizado where id = :id and excluido_em is null")
                .param("id", id)
                .query(CamposPersonalizados::campo)
                .optional()
                .orElseThrow(CamposPersonalizados::naoEncontrado);
    }

    private Campo travar(long id, long versao) {
        Campo atual = jdbc.sql("select " + COLUNAS + " from campo_personalizado where id = :id and excluido_em is null"
                        + " for update")
                .param("id", id)
                .query(CamposPersonalizados::campo)
                .optional()
                .orElseThrow(CamposPersonalizados::naoEncontrado);
        if (atual.versao() != versao) {
            throw FalhaCadastro.conflitoConcorrente();
        }
        return atual;
    }

    private boolean temValores(long campoId) {
        return jdbc.sql("select exists (select 1 from associado_campo_valor where campo_id = :campo)")
                .param("campo", campoId)
                .query(Boolean.class)
                .single();
    }

    private static DadosCampo validar(DadosCampo dados) {
        String nome = Textos.obrigatorio("nome", dados.nome(), TAMANHO_MAXIMO_NOME, "o nome do campo");
        if (nome.length() < TAMANHO_MINIMO_NOME) {
            throw FalhaCadastro.campoInvalido(
                    "nome", "Informe um nome de " + TAMANHO_MINIMO_NOME + " a " + TAMANHO_MAXIMO_NOME + " caracteres.");
        }
        if (dados.tipo() == null) {
            throw FalhaCadastro.campoInvalido("tipo", "Selecione o tipo do campo.");
        }
        String descricao = Textos.opcional("descricao", dados.descricao(), TAMANHO_MAXIMO_DESCRICAO);
        return new DadosCampo(nome, dados.tipo(), descricao, dados.obrigatorio());
    }

    private static String normalizar(Campo campo, String valor) {
        String limpo = Textos.limpar(valor);
        if (limpo == null) {
            return null;
        }
        String chave = chave(campo.id());
        return switch (campo.tipo()) {
            case TEXTO_CURTO -> Textos.opcional(chave, limpo, TAMANHO_MAXIMO_TEXTO);
            case DATA -> {
                try {
                    yield LocalDate.parse(limpo).toString();
                } catch (DateTimeParseException e) {
                    throw FalhaCadastro.campoInvalido(chave, "Informe uma data válida.");
                }
            }
            case SIM_NAO -> {
                String opcao = limpo.toUpperCase(Locale.ROOT);
                if (!opcao.equals("SIM") && !opcao.equals("NAO")) {
                    throw FalhaCadastro.campoInvalido(chave, "Escolha Sim ou Não.");
                }
                yield opcao;
            }
        };
    }

    private static String chave(long campoId) {
        return "camposPersonalizados." + campoId;
    }

    private static Campo campo(ResultSet rs, int linha) throws SQLException {
        return new Campo(
                rs.getLong("id"),
                rs.getString("nome"),
                Tipo.valueOf(rs.getString("tipo")),
                rs.getString("descricao"),
                rs.getBoolean("obrigatorio"),
                rs.getBoolean("ativo"),
                rs.getInt("ordem"),
                rs.getLong("versao"));
    }

    private static FalhaCadastro nomeEmUso() {
        return FalhaCadastro.conflito("CAMPO_JA_CADASTRADO", "nome", "Já existe um campo personalizado com este nome.");
    }

    private static FalhaCadastro naoEncontrado() {
        return FalhaCadastro.naoEncontrado("CAMPO_NAO_ENCONTRADO", "Campo personalizado não encontrado.");
    }
}

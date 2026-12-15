package br.com.emconta.associados.cadastro;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.PendenciaAtribuida;
import br.com.emconta.associados.cadastro.HistoricoCadastro.Diferencas;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pendências cadastrais (M7, decisões provisórias de 06/12/2026). Abertas à mão (qualquer categoria) ou por
 * regras automáticas, conferidas de novo a cada mudança no cadastro, nos contatos e nos documentos:
 *
 * <ul>
 *   <li><b>Documento obrigatório faltando</b> ({@code DOCUMENTO_OBRIGATORIO}): PF precisa de identificação com foto
 *       e comprovante de endereço; PJ, de contrato social e cartão CNPJ. Uma pendência por documento.
 *   <li><b>Sem meio de contato</b> ({@code SEM_MEIO_DE_CONTATO}): nenhum contato ativo (todo contato tem telefone ou
 *       e-mail, então faltar meio de contato é não ter contato).
 *   <li><b>Documento duplicado</b> ({@code DOCUMENTO_DUPLICADO}): o mesmo arquivo (SHA-256) entre os documentos
 *       ativos de outro associado. Uma pendência por associado do par.
 * </ul>
 *
 * A automática fecha sozinha quando a regra deixa de valer. A manual é resolvida com motivo; a de documento
 * duplicado também, depois de revisada (e não reabre para o mesmo par). A correção de CPF/CNPJ só existe aqui,
 * dentro de uma pendência de duplicidade ou de cadastro, com {@code pendencias:tratar}, e entra no histórico.
 */
@Service
public class PendenciasCadastro {

    public enum Categoria {
        DOCUMENTACAO,
        CADASTRO,
        CONTATO,
        UC,
        DUPLICIDADE,
        /** Aberta pela cobrança (M12). */
        FINANCEIRO,
        /** Para o time de rateio (ex.: associado a descadastrar na Energisa). */
        RATEIO
    }

    public enum Regra {
        DOCUMENTO_OBRIGATORIO,
        SEM_MEIO_DE_CONTATO,
        DOCUMENTO_DUPLICADO,
        /** Cobrança que precisa de revisão (título bloqueado na Solução 360, segunda via de fatura já paga). */
        REVISAO_COBRANCA,
        /** Dados do pagador incompletos para emitir a cobrança (DP-12); fecha quando o endereço é completado. */
        DADOS_PAGADOR,
        /** Pedido de alteração cadastral feito pelo cliente no app/portal; resolvido por uma pessoa, com motivo. */
        ALTERACAO_CLIENTE,
        /**
         * Associado com a primeira cobrança emitida e sem vendedor no cadastro: nenhuma comissão nasce. Fecha sozinha
         * quando a comissão é criada (o vendedor foi informado).
         */
        SEM_VENDEDOR,
        /**
         * Associado marcado "Descadastrar" (pediu cancelamento e assinou o termo): o rateio notifica a Energisa e para a
         * compensação. Fecha sozinha quando a marca sai (a saída foi concluída e o associado ficou inativo). A referência
         * {@code INADIMPLENCIA} marca a exclusão da usina pela régua de cobrança.
         */
        DESCADASTRAR,
        /**
         * Retirar o protesto e a negativação do associado: abre quando o caso de inadimplência é regularizado (prazo de 5
         * dias úteis) ou prescreve. Resolvida por uma pessoa, com o registro da retirada.
         */
        RETIRAR_PROTESTO_NEGATIVACAO,
        /**
         * A fatura lida traz classificação tarifária diferente da informada na UC: a UC não muda. Resolvida por uma
         * pessoa, que confere e corrige a UC se for o caso.
         */
        CLASSIFICACAO_DIVERGENTE
    }

    /** Regras conferidas a cada mudança do cadastro; as da cobrança só abrem pela cobrança. */
    private static final String REGRAS_CADASTRO =
            "('DOCUMENTO_OBRIGATORIO', 'SEM_MEIO_DE_CONTATO', 'DOCUMENTO_DUPLICADO')";

    public enum Situacao {
        ABERTA,
        RESOLVIDA
    }

    public enum TipoEvento {
        IDENTIFICADA,
        ATRIBUIDA,
        DOCUMENTO_CORRIGIDO,
        RESOLVIDA,
        RESOLVIDA_PELO_SISTEMA
    }

    public record Pendencia(
            long id,
            long associadoId,
            String associadoNome,
            TipoPessoa associadoTipo,
            Categoria categoria,
            String descricao,
            boolean automatica,
            Regra regra,
            String referencia,
            Situacao situacao,
            Long responsavelId,
            Instant identificadaEm,
            Long identificadaPor,
            Instant resolvidaEm,
            Long resolvidaPor,
            String resolucao,
            long versao) {}

    public record Evento(TipoEvento tipo, String detalhe, Long autorId, Instant ocorridoEm) {}

    /** Os dois cadastros de uma duplicidade, sem o documento completo. */
    public record Cadastro(long id, String nome, String documentoMascarado, Instant cadastradoEm, long ucs) {}

    public record Detalhe(Pendencia pendencia, List<Evento> eventos, List<Cadastro> cadastros) {}

    public record Filtro(
            Situacao situacao,
            String busca,
            Categoria categoria,
            Long responsavelId,
            Long associadoId,
            Instant desde,
            Instant ate) {}

    public record Contagens(long abertas, long associados, long documentos, long ucs) {}

    public record Pagina(Page<Pendencia> pendencias, Contagens contagens) {}

    static final Map<TipoPessoa, List<TipoDocumento>> OBRIGATORIOS = Map.of(
            TipoPessoa.PF, List.of(TipoDocumento.IDENTIFICACAO, TipoDocumento.COMPROVANTE_ENDERECO),
            TipoPessoa.PJ, List.of(TipoDocumento.CONTRATO_SOCIAL, TipoDocumento.CARTAO_CNPJ));

    private static final int MAXIMO_DESCRICAO = 300;
    private static final int MAXIMO_MOTIVO = 500;

    private final JdbcClient jdbc;
    private final AssociadoRepository associados;
    private final HistoricoCadastro historico;
    private final Autoria autoria;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    PendenciasCadastro(
            JdbcClient jdbc,
            AssociadoRepository associados,
            HistoricoCadastro historico,
            Autoria autoria,
            ApplicationEventPublisher eventos,
            Clock clock) {
        this.jdbc = jdbc;
        this.associados = associados;
        this.historico = historico;
        this.autoria = autoria;
        this.eventos = eventos;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ regras automáticas

    private record Esperada(Regra regra, String referencia, Categoria categoria, String descricao) {
        String chave() {
            return regra + ":" + (referencia == null ? "" : referencia);
        }
    }

    /**
     * Confere as regras do associado (e dos que dividem com ele um arquivo de documento): abre o que falta e fecha
     * pelo sistema o que deixou de valer. Roda na transação de quem mudou o cadastro.
     */
    @Transactional
    public void verificar(long associadoId) {
        Set<Long> outros = verificarUm(associadoId);
        outros.forEach(this::verificarUm);
    }

    /** Confere todos os associados (carga inicial e conferência periódica). Devolve quantos foram conferidos. */
    @Transactional
    public int verificarTodos() {
        List<Long> ids = jdbc.sql("select id from associado order by id")
                .query(Long.class)
                .list();
        ids.forEach(this::verificarUm);
        return ids.size();
    }

    private Set<Long> verificarUm(long associadoId) {
        Optional<Map<String, Object>> associado = jdbc
                .sql("select id, tipo from associado where id = :id")
                .param("id", associadoId)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
        if (associado.isEmpty()) {
            return Set.of();
        }
        TipoPessoa tipo = TipoPessoa.valueOf((String) associado.get().get("tipo"));
        Map<String, Esperada> esperadas = new LinkedHashMap<>();
        Set<String> presentes = new LinkedHashSet<>(jdbc.sql(
                        "select distinct tipo from associado_documento where associado_id = :id and removido_em is null")
                .param("id", associadoId)
                .query(String.class)
                .list());
        for (TipoDocumento obrigatorio : OBRIGATORIOS.get(tipo)) {
            if (!presentes.contains(obrigatorio.name())) {
                Esperada e = new Esperada(
                        Regra.DOCUMENTO_OBRIGATORIO,
                        obrigatorio.name(),
                        Categoria.DOCUMENTACAO,
                        obrigatorio.rotulo() + " ausente");
                esperadas.put(e.chave(), e);
            }
        }
        long contatos = jdbc.sql(
                        "select count(*) from associado_contato where associado_id = :id and removido_em is null")
                .param("id", associadoId)
                .query(Long.class)
                .single();
        if (contatos == 0) {
            Esperada e = new Esperada(
                    Regra.SEM_MEIO_DE_CONTATO, null, Categoria.CONTATO, "Sem meio de contato (telefone ou e-mail)");
            esperadas.put(e.chave(), e);
        }
        Set<Long> outros = new LinkedHashSet<>();
        jdbc.sql("select distinct o.associado_id, a.nome from associado_documento d join associado_documento o"
                        + " on o.sha256 = d.sha256 and o.associado_id <> d.associado_id and o.removido_em is null"
                        + " join associado a on a.id = o.associado_id"
                        + " where d.associado_id = :id and d.removido_em is null")
                .param("id", associadoId)
                .query((rs, n) -> {
                    long outro = rs.getLong(1);
                    outros.add(outro);
                    Esperada e = new Esperada(
                            Regra.DOCUMENTO_DUPLICADO,
                            String.valueOf(outro),
                            Categoria.DUPLICIDADE,
                            "Documento igual ao do cadastro de " + rs.getString(2));
                    return esperadas.put(e.chave(), e);
                })
                .list();
        // Par de duplicidade já revisado por uma pessoa não reabre.
        Set<String> revisadas = new LinkedHashSet<>(jdbc.sql("select concat(regra, ':', coalesce(referencia, ''))"
                        + " from pendencia where associado_id = :id and regra = 'DOCUMENTO_DUPLICADO'"
                        + " and situacao = 'RESOLVIDA' and resolvida_por is not null")
                .param("id", associadoId)
                .query(String.class)
                .list());
        revisadas.forEach(esperadas::remove);

        Map<String, Long> abertas = new LinkedHashMap<>();
        jdbc.sql("select id, concat(regra, ':', coalesce(referencia, '')) chave from pendencia"
                        + " where associado_id = :id and situacao = 'ABERTA' and origem = 'AUTOMATICA'"
                        + " and regra in " + REGRAS_CADASTRO)
                .param("id", associadoId)
                .query((rs, n) -> abertas.put(rs.getString("chave"), rs.getLong("id")))
                .list();
        Instant agora = clock.instant();
        for (Esperada e : esperadas.values()) {
            if (!abertas.containsKey(e.chave())) {
                abrir(associadoId, e.categoria(), e.descricao(), e.regra(), e.referencia(), null, agora);
            }
        }
        abertas.forEach((chave, id) -> {
            if (!esperadas.containsKey(chave)) {
                fechar(id, null, "A regra deixou de valer depois da mudança no cadastro.", agora);
            }
        });
        if (enderecoCompleto(associadoId)) {
            jdbc.sql("select id from pendencia where associado_id = :id and situacao = 'ABERTA'"
                            + " and regra = 'DADOS_PAGADOR'")
                    .param("id", associadoId)
                    .query(Long.class)
                    .list()
                    .forEach(id -> fechar(id, null, "Endereço do pagador completado no cadastro.", agora));
        }
        return outros;
    }

    /** CEP, logradouro, número, bairro, cidade e UF: o mínimo para o pagador do boleto (DP-12). */
    private boolean enderecoCompleto(long associadoId) {
        return jdbc.sql(
                                "select count(*) from associado where id = :id and endereco_cep is not null"
                                        + " and endereco_logradouro is not null and endereco_numero is not null"
                                        + " and endereco_bairro is not null and endereco_cidade is not null and endereco_uf is not null")
                        .param("id", associadoId)
                        .query(Long.class)
                        .single()
                > 0;
    }

    /**
     * Pendência automática aberta por outro módulo (cobrança). Uma aberta por associado, regra e referência: se já
     * existe, nada muda. Devolve o id (ou -1 se outra transação a abriu ao mesmo tempo).
     */
    @Transactional
    public long abrirAutomatica(
            long associadoId, Categoria categoria, Regra regra, String referencia, String descricao) {
        Long existente = jdbc.sql("select id from pendencia where associado_id = :id and situacao = 'ABERTA'"
                        + " and regra = :regra and coalesce(referencia, '') = :referencia")
                .param("id", associadoId)
                .param("regra", regra.name())
                .param("referencia", referencia == null ? "" : referencia)
                .query(Long.class)
                .optional()
                .orElse(null);
        if (existente != null) {
            return existente;
        }
        String texto =
                descricao.length() <= MAXIMO_DESCRICAO ? descricao : descricao.substring(0, MAXIMO_DESCRICAO - 1) + "…";
        return abrir(associadoId, categoria, texto, regra, referencia, null, clock.instant());
    }

    private long abrir(
            long associadoId,
            Categoria categoria,
            String descricao,
            Regra regra,
            String referencia,
            Long autor,
            Instant agora) {
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        try {
            jdbc.sql("insert into pendencia (associado_id, categoria, descricao, origem, regra, referencia, situacao,"
                            + " identificada_em, identificada_por) values (:associado, :categoria, :descricao, :origem,"
                            + " :regra, :referencia, 'ABERTA', :agora, :autor)")
                    .param("associado", associadoId)
                    .param("categoria", categoria.name())
                    .param("descricao", descricao)
                    .param("origem", regra == null ? "MANUAL" : "AUTOMATICA")
                    .param("regra", regra == null ? null : regra.name())
                    .param("referencia", referencia)
                    .param("agora", Timestamp.from(agora))
                    .param("autor", autor)
                    .update(chave);
        } catch (DuplicateKeyException e) {
            return -1; // outra transação abriu a mesma pendência automática
        }
        long id = chave.getKey().longValue();
        evento(id, TipoEvento.IDENTIFICADA, regra == null ? null : "Regra " + regra.name(), autor, agora);
        return id;
    }

    /** Fecha (pelo sistema) a pendência automática aberta da regra no associado, se houver. */
    @Transactional
    public void fecharAutomatica(long associadoId, Regra regra, String resolucao) {
        Instant agora = clock.instant();
        jdbc.sql("select id from pendencia where associado_id = :a and situacao = 'ABERTA' and regra = :r")
                .param("a", associadoId)
                .param("r", regra.name())
                .query(Long.class)
                .list()
                .forEach(id -> fechar(id, null, resolucao, agora));
    }

    private void fechar(long id, Long autor, String resolucao, Instant agora) {
        jdbc.sql("update pendencia set situacao = 'RESOLVIDA', resolvida_em = :agora, resolvida_por = :autor,"
                        + " resolucao = :resolucao, versao = versao + 1 where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("resolucao", resolucao)
                .param("id", id)
                .update();
        evento(id, autor == null ? TipoEvento.RESOLVIDA_PELO_SISTEMA : TipoEvento.RESOLVIDA, resolucao, autor, agora);
    }

    private void evento(long pendencia, TipoEvento tipo, String detalhe, Long autor, Instant agora) {
        jdbc.sql("insert into pendencia_evento (pendencia_id, tipo, detalhe, autor_usuario_id, ocorrido_em)"
                        + " values (:pendencia, :tipo, :detalhe, :autor, :agora)")
                .param("pendencia", pendencia)
                .param("tipo", tipo.name())
                .param(
                        "detalhe",
                        detalhe == null || detalhe.length() <= 500 ? detalhe : detalhe.substring(0, 499) + "…")
                .param("autor", autor)
                .param("agora", Timestamp.from(agora))
                .update();
    }

    // ------------------------------------------------------------------ tratamento

    /** Abertura manual. Responsável opcional (usuário ativo); com ele, avisa a pessoa. */
    @Transactional
    public long abrirManual(long autor, long associadoId, Categoria categoria, String descricao, Long responsavel) {
        associados.travar(associadoId).orElseThrow(CadastroAssociados::associadoNaoEncontrado);
        if (categoria == null) {
            throw FalhaCadastro.campoInvalido("categoria", "Escolha a categoria.");
        }
        String texto = texto("descricao", descricao, MAXIMO_DESCRICAO, "Descreva a pendência.");
        exigirAtivo(responsavel);
        Instant agora = clock.instant();
        long id = abrir(associadoId, categoria, texto, null, null, autor, agora);
        if (responsavel != null) {
            atribuirSemConferir(autor, id, responsavel, agora);
        }
        return id;
    }

    @Transactional
    public void atribuir(long autor, long id, long versao, Long responsavel) {
        Pendencia p = travarAberta(id, versao);
        exigirAtivo(responsavel);
        if (Objects.equals(p.responsavelId(), responsavel)) {
            return;
        }
        atribuirSemConferir(autor, id, responsavel, clock.instant());
    }

    private void atribuirSemConferir(long autor, long id, Long responsavel, Instant agora) {
        jdbc.sql("update pendencia set responsavel_id = :responsavel, versao = versao + 1 where id = :id")
                .param("responsavel", responsavel)
                .param("id", id)
                .update();
        String nome = responsavel == null
                ? "ninguém"
                : autoria.nomes(List.of(responsavel)).getOrDefault(responsavel, "—");
        evento(id, TipoEvento.ATRIBUIDA, "Atribuída a " + nome, autor, agora);
        if (responsavel != null && responsavel != autor) {
            Pendencia p = pendencia(id);
            eventos.publishEvent(
                    new PendenciaAtribuida(id, p.associadoId(), p.associadoNome(), p.descricao(), responsavel, autor));
        }
    }

    /**
     * Resolução por uma pessoa, com motivo: a manual sempre; a automática só a de documento duplicado (revisada,
     * não reabre para o mesmo par). As demais automáticas fecham sozinhas quando o cadastro é corrigido.
     */
    @Transactional
    public void resolver(long autor, long id, long versao, String motivo) {
        Pendencia p = travarAberta(id, versao);
        if (p.automatica()
                && p.regra() != Regra.DOCUMENTO_DUPLICADO
                && p.regra() != Regra.REVISAO_COBRANCA
                && p.regra() != Regra.ALTERACAO_CLIENTE
                && p.regra() != Regra.RETIRAR_PROTESTO_NEGATIVACAO
                && p.regra() != Regra.CLASSIFICACAO_DIVERGENTE) {
            throw FalhaCadastro.conflito(
                    "PENDENCIA_AUTOMATICA",
                    null,
                    "Esta pendência fecha sozinha quando o cadastro for corrigido ("
                            + p.descricao().toLowerCase() + ").");
        }
        fechar(id, autor, texto("motivo", motivo, MAXIMO_MOTIVO, "Informe o motivo."), clock.instant());
    }

    /**
     * Correção do CPF/CNPJ, só dentro de uma pendência aberta de duplicidade ou de cadastro: confere o documento,
     * a unicidade e grava no histórico (documento mascarado, antes e depois, e o motivo na referência). Resolve a
     * pendência com o motivo e confere de novo as regras dos associados envolvidos.
     */
    @Transactional
    public void corrigirDocumento(long autor, long id, long versao, String documento, String motivo) {
        Pendencia p = travarAberta(id, versao);
        if (p.categoria() != Categoria.DUPLICIDADE && p.categoria() != Categoria.CADASTRO) {
            throw FalhaCadastro.conflito(
                    "CORRECAO_NAO_PERMITIDA",
                    null,
                    "O CPF/CNPJ só é corrigido numa pendência de duplicidade ou de cadastro.");
        }
        String razao = texto("motivo", motivo, MAXIMO_MOTIVO, "Informe o motivo da correção.");
        Associado associado =
                associados.travar(p.associadoId()).orElseThrow(CadastroAssociados::associadoNaoEncontrado);
        TipoPessoa tipo = associado.getTipo();
        String novo = Documentos.normalizar(documento == null ? "" : documento);
        boolean valido = tipo == TipoPessoa.PF ? Documentos.cpfValido(novo) : Documentos.cnpjValido(novo);
        if (!valido) {
            throw FalhaCadastro.documentoInvalido(tipo);
        }
        String antes = associado.getDocumento();
        if (antes.equals(novo)) {
            throw FalhaCadastro.campoInvalido("documento", "Informe um documento diferente do atual.");
        }
        associados.idPorDocumento(novo).ifPresent(existente -> {
            throw FalhaCadastro.documentoJaCadastrado(existente);
        });
        Instant agora = clock.instant();
        associado.corrigirDocumento(novo, autor, agora);
        try {
            associados.flush();
        } catch (DataIntegrityViolationException e) {
            throw FalhaCadastro.documentoJaCadastrado(null);
        }
        historico.registrar(
                p.associadoId(),
                null,
                null,
                limitar("Pendência " + id + " · " + razao, 200),
                AcaoHistorico.ASSOCIADO_ALTERADO,
                autor,
                new Diferencas()
                        .comparar("documento", Documentos.mascarar(tipo, antes), Documentos.mascarar(tipo, novo)));
        evento(id, TipoEvento.DOCUMENTO_CORRIGIDO, razao, autor, agora);
        fechar(id, autor, razao, agora);
        verificar(p.associadoId());
        if (p.regra() == Regra.DOCUMENTO_DUPLICADO && p.referencia() != null) {
            verificarUm(Long.parseLong(p.referencia()));
        }
    }

    private static String limitar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }

    private static String texto(String campo, String valor, int maximo, String vazio) {
        String limpo = valor == null ? "" : valor.strip();
        if (limpo.isEmpty()) {
            throw FalhaCadastro.campoInvalido(campo, vazio);
        }
        if (limpo.length() > maximo) {
            throw FalhaCadastro.campoInvalido(campo, "Use no máximo " + maximo + " caracteres.");
        }
        return limpo;
    }

    private void exigirAtivo(Long usuario) {
        if (usuario != null && !autoria.ativos(List.of(usuario)).contains(usuario)) {
            throw FalhaCadastro.campoInvalido("responsavelId", "Escolha um usuário ativo da equipe.");
        }
    }

    private Pendencia travarAberta(long id, long versao) {
        Pendencia p = jdbc.sql(SELECT + " where p.id = :id for update of p")
                .param("id", id)
                .query(PendenciasCadastro::pendencia)
                .optional()
                .orElseThrow(PendenciasCadastro::naoEncontrada);
        if (p.versao() != versao) {
            throw FalhaCadastro.conflitoConcorrente();
        }
        if (p.situacao() == Situacao.RESOLVIDA) {
            throw FalhaCadastro.conflito("PENDENCIA_RESOLVIDA", null, "Esta pendência já foi resolvida.");
        }
        return p;
    }

    static FalhaCadastro naoEncontrada() {
        return FalhaCadastro.naoEncontrado("PENDENCIA_NAO_ENCONTRADA", "Pendência não encontrada.");
    }

    // ------------------------------------------------------------------ consultas

    private static final String SELECT = "select p.*, a.nome associado_nome, a.tipo associado_tipo from pendencia p"
            + " join associado a on a.id = p.associado_id";

    private static final Map<String, String> ORDENS = Map.of(
            "identificadaEm", "p.identificada_em",
            "associado", "a.nome",
            "categoria", "p.categoria",
            "resolvidaEm", "p.resolvida_em");

    @Transactional(readOnly = true)
    public Pagina listar(Filtro filtro, String ordem, int pagina, int tamanho) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        condicoes.add("p.situacao = :situacao");
        params.put("situacao", (filtro.situacao() == null ? Situacao.ABERTA : filtro.situacao()).name());
        if (filtro.categoria() != null) {
            condicoes.add("p.categoria = :categoria");
            params.put("categoria", filtro.categoria().name());
        }
        if (filtro.responsavelId() != null) {
            condicoes.add("p.responsavel_id = :responsavel");
            params.put("responsavel", filtro.responsavelId());
        }
        if (filtro.associadoId() != null) {
            condicoes.add("p.associado_id = :associado");
            params.put("associado", filtro.associadoId());
        }
        if (filtro.desde() != null) {
            condicoes.add("p.identificada_em >= :desde");
            params.put("desde", Timestamp.from(filtro.desde()));
        }
        if (filtro.ate() != null) {
            condicoes.add("p.identificada_em < :ate");
            params.put("ate", Timestamp.from(filtro.ate()));
        }
        String termo = filtro.busca() == null ? "" : filtro.busca().strip();
        if (!termo.isEmpty()) {
            condicoes.add("(a.nome like :trecho escape '!' or p.descricao like :trecho escape '!')");
            params.put(
                    "trecho", "%" + termo.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        String where = " where " + String.join(" and ", condicoes);
        String coluna = "p.identificada_em";
        String sentido = "desc";
        if (ordem != null && !ordem.isBlank()) {
            boolean desc = ordem.startsWith("-");
            coluna = ORDENS.getOrDefault(desc ? ordem.substring(1) : ordem, coluna);
            sentido = desc ? "desc" : "asc";
        }
        long total = jdbc.sql("select count(*) from pendencia p join associado a on a.id = p.associado_id" + where)
                .params(params)
                .query(Long.class)
                .single();
        List<Pendencia> itens = jdbc.sql(SELECT + where + " order by " + coluna + " " + sentido
                        + ", p.id desc limit :limite offset :deslocamento")
                .params(params)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query(PendenciasCadastro::pendencia)
                .list();
        Contagens contagens = jdbc.sql("select count(*), count(distinct associado_id),"
                        + " coalesce(sum(categoria = 'DOCUMENTACAO'), 0), coalesce(sum(categoria = 'UC'), 0)"
                        + " from pendencia where situacao = 'ABERTA'")
                .query((rs, n) -> new Contagens(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)))
                .single();
        return new Pagina(new PageImpl<>(itens, PageRequest.of(pagina, tamanho), total), contagens);
    }

    @Transactional(readOnly = true)
    public Detalhe detalhe(long id) {
        Pendencia p = pendencia(id);
        List<Evento> eventosPendencia = jdbc.sql("select tipo, detalhe, autor_usuario_id, ocorrido_em"
                        + " from pendencia_evento where pendencia_id = :id order by ocorrido_em, id")
                .param("id", id)
                .query((rs, n) -> new Evento(
                        TipoEvento.valueOf(rs.getString(1)),
                        rs.getString(2),
                        rs.getObject(3, Long.class),
                        rs.getTimestamp(4).toInstant()))
                .list();
        List<Cadastro> cadastros = List.of();
        if (p.categoria() == Categoria.DUPLICIDADE) {
            List<Long> ids = new ArrayList<>(List.of(p.associadoId()));
            if (p.regra() == Regra.DOCUMENTO_DUPLICADO && p.referencia() != null) {
                ids.add(Long.parseLong(p.referencia()));
            }
            cadastros = jdbc.sql("select a.id, a.nome, a.tipo, a.documento, a.criado_em,"
                            + " (select count(*) from unidade_consumidora u where u.associado_id = a.id) ucs"
                            + " from associado a where a.id in (:ids) order by a.criado_em")
                    .param("ids", ids)
                    .query((rs, n) -> new Cadastro(
                            rs.getLong("id"),
                            rs.getString("nome"),
                            Documentos.mascarar(TipoPessoa.valueOf(rs.getString("tipo")), rs.getString("documento")),
                            rs.getTimestamp("criado_em").toInstant(),
                            rs.getLong("ucs")))
                    .list();
        }
        return new Detalhe(p, eventosPendencia, cadastros);
    }

    private Pendencia pendencia(long id) {
        return jdbc.sql(SELECT + " where p.id = :id")
                .param("id", id)
                .query(PendenciasCadastro::pendencia)
                .optional()
                .orElseThrow(PendenciasCadastro::naoEncontrada);
    }

    private static Pendencia pendencia(ResultSet rs, int n) throws SQLException {
        String regra = rs.getString("regra");
        return new Pendencia(
                rs.getLong("id"),
                rs.getLong("associado_id"),
                rs.getString("associado_nome"),
                TipoPessoa.valueOf(rs.getString("associado_tipo")),
                Categoria.valueOf(rs.getString("categoria")),
                rs.getString("descricao"),
                "AUTOMATICA".equals(rs.getString("origem")),
                regra == null ? null : Regra.valueOf(regra),
                rs.getString("referencia"),
                Situacao.valueOf(rs.getString("situacao")),
                rs.getObject("responsavel_id", Long.class),
                rs.getTimestamp("identificada_em").toInstant(),
                rs.getObject("identificada_por", Long.class),
                rs.getTimestamp("resolvida_em") == null
                        ? null
                        : rs.getTimestamp("resolvida_em").toInstant(),
                rs.getObject("resolvida_por", Long.class),
                rs.getString("resolucao"),
                rs.getLong("versao"));
    }
}

package br.com.emconta.faturamento.faturas;

import br.com.emconta.associados.UnidadesConsumidoras;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.faturamento.faturas.Faturas.Divergencia;
import br.com.emconta.faturamento.faturas.Faturas.Situacao;
import br.com.emconta.faturamento.faturas.Faturas.TipoEvento;
import br.com.emconta.faturamento.faturas.Faturas.UcNoDocumento;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import br.com.emconta.integracoes.ArmazenamentoObjetos.FalhaArmazenamento;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Importação da fatura da concessionária no fluxo da UC, em etapas curtas e sem transação aberta durante
 * a cópia e a leitura do arquivo:
 *
 * <ol>
 *   <li>confere UC (do associado da rota), tipo e extensão declarados;
 *   <li>copia para um temporário com limite de tamanho, calcula o SHA-256 e exige o cabeçalho de PDF;
 *   <li>o mesmo arquivo já registrado como fatura é recusado; já em aberto nesta UC, devolve a mesma
 *       importação (com evento de reenvio), sem gravar nada;
 *   <li>lê o PDF (estrutura, páginas, texto) e, se o layout for reconhecido ({@link LayoutEnergisaMs}),
 *       extrai os campos e confere a UC pelo campo "Número da UC" (um número em outro trecho não conta);
 *   <li>grava o original no armazenamento privado e registra a importação AGUARDANDO_CONFERENCIA, com a
 *       linha da UC travada (serializa as importações e confirmações da mesma UC).
 * </ol>
 *
 * <p>Confirmação: com a UC e a importação travadas, confere versão, situação e a UC no documento (só
 * {@code ENCONTRADA} segue; os dados continuam sendo conferidos e confirmados pelo operador). Se já
 * existir fatura da mesma UC e competência, a importação fica EM_CONFLITO com as divergências e a
 * existente não é alterada (resultado {@link EmConflito}, gravado); senão registra a fatura. O índice
 * único (UC, competência) garante o mesmo resultado se uma checagem falhar.
 *
 * <p>O arquivo original nunca é apagado depois de registrado, inclusive em importações descartadas. Só um
 * objeto gravado cuja importação não chegou a ser registrada é removido (se a remoção falhar, fica um
 * objeto órfão sem referência, registrado no log só pelo tipo da falha).
 */
@Service
@EnableConfigurationProperties(FaturasProperties.class)
public class ImportacoesFatura {

    private static final Logger log = LoggerFactory.getLogger(ImportacoesFatura.class);

    static final String MIME_PDF = "application/pdf";
    private static final String PREFIXO_CHAVE = "faturas-concessionaria/";
    private static final byte[] CABECALHO_PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    /** A especificação do PDF tolera bytes antes do cabeçalho; os leitores procuram no primeiro 1 KB. */
    private static final int JANELA_CABECALHO = 1024;

    static final int TAMANHO_MAXIMO_MOTIVO = 500;
    private static final int TAMANHO_MAXIMO_NOME = 120;
    private static final Pattern PROIBIDOS_NO_NOME =
            Pattern.compile("[\\p{Cntrl}<>:\"/\\\\|?*\\u202A-\\u202E\\u2066-\\u2069]");

    private final JdbcClient jdbc;
    private final UnidadesConsumidoras ucs;
    private final ArmazenamentoObjetos armazenamento;
    private final FaturasProperties propriedades;
    private final JsonMapper json;
    private final Clock clock;
    private final TransactionTemplate transacao;
    private final org.springframework.context.ApplicationEventPublisher eventos;

    ImportacoesFatura(
            JdbcClient jdbc,
            UnidadesConsumidoras ucs,
            ArmazenamentoObjetos armazenamento,
            FaturasProperties propriedades,
            JsonMapper json,
            Clock clock,
            PlatformTransactionManager transacoes,
            org.springframework.context.ApplicationEventPublisher eventos) {
        this.eventos = eventos;
        this.jdbc = jdbc;
        this.ucs = ucs;
        this.armazenamento = armazenamento;
        this.propriedades = propriedades;
        this.json = json;
        this.clock = clock;
        this.transacao = new TransactionTemplate(transacoes);
        this.transacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Arquivo vindo da requisição: nome e tipo declarados pelo navegador (não confiáveis) e o conteúdo. */
    public record ArquivoEnviado(String nomeOriginal, String mimeDeclarado, InputStream conteudo) {}

    /** @param repetida o mesmo arquivo já estava em aberto nesta UC: é a importação existente */
    public record Importada(long importacaoId, boolean repetida) {}

    record Copia(long tamanho, String sha256, boolean cabecalhoPdf) {}

    /** Resultado da leitura do documento para a UC da rota. */
    record Lida(
            UcNoDocumento ucNoDocumento,
            String ucDocumento,
            Faturas.Leitura leitura,
            DadosFatura extraidos,
            Map<String, String> pendencias) {}

    public Importada importar(long ator, long associadoId, long ucId, ArquivoEnviado arquivo) {
        ResumoUc uc = ConsultaFaturas.daRota(ucs.obter(ucId), associadoId);
        String nome = nomeSeguro(arquivo.nomeOriginal());
        if (nome == null
                || !nome.toLowerCase(Locale.ROOT).endsWith(".pdf")
                || !MIME_PDF.equals(arquivo.mimeDeclarado())) {
            throw FalhaFaturas.arquivoInvalido("Envie a fatura da concessionária em PDF (arquivo .pdf).");
        }
        Path temporario = null;
        try {
            temporario = Files.createTempFile("emconta-fatura-", ".tmp");
            Copia copia = copiar(
                    arquivo.conteudo(), temporario, propriedades.limiteArquivo().toBytes());
            if (copia.tamanho() == 0) {
                throw FalhaFaturas.arquivoInvalido("Arquivo vazio.");
            }
            if (!copia.cabecalhoPdf()) {
                throw FalhaFaturas.arquivoInvalido("O conteúdo do arquivo não é um PDF.");
            }
            LeituraPdf.Resultado leitura;
            Optional<Importada> repetida = transacao.execute(status -> {
                travarUc(associadoId, ucId);
                return emAberto(ator, ucId, copia.sha256());
            });
            if (repetida.isPresent()) {
                return repetida.get();
            }
            try {
                leitura = LeituraPdf.ler(temporario, propriedades.maximoPaginas());
            } catch (LeituraPdf.Invalido e) {
                throw FalhaFaturas.arquivoInvalido(e.getMessage());
            }
            return importarLido(ator, uc, null, nome, temporario, copia, leitura, null);
        } catch (IOException e) {
            throw FalhaFaturas.indisponivel(
                    "ARQUIVO_NAO_RECEBIDO", "Não foi possível receber o arquivo. Tente de novo.");
        } finally {
            apagar(temporario);
        }
    }

    /**
     * Guarda o original (ou reaproveita {@code chaveExistente}, já guardada pelo lote) e abre a importação para a
     * UC. O arquivo já foi copiado, conferido como PDF e lido.
     */
    Importada importarLido(
            long ator,
            ResumoUc uc,
            Long lote,
            String nome,
            Path temporario,
            Copia copia,
            LeituraPdf.Resultado leitura,
            String chaveExistente) {
        long associadoId = uc.associadoId();
        long ucId = uc.id();
        {
            if (!armazenamento.configurado()) {
                throw FalhaFaturas.indisponivel(
                        "ARMAZENAMENTO_NAO_CONFIGURADO", "O armazenamento de arquivos não está configurado.");
            }
            String chave = chaveExistente != null ? chaveExistente : PREFIXO_CHAVE + UUID.randomUUID();
            if (chaveExistente == null) {
                gravarObjeto(chave, temporario);
            }
            Lida lida = lida(leitura, uc);
            Importada importada;
            try {
                importada = transacao.execute(status ->
                        registrar(ator, associadoId, ucId, lote, nome, copia, chave, leitura.paginas(), lida));
            } catch (RuntimeException e) {
                if (chaveExistente == null) {
                    removerObjeto(chave);
                }
                throw e;
            }
            if (importada.repetida() && chaveExistente == null) {
                removerObjeto(chave); // um envio simultâneo do mesmo arquivo registrou primeiro
            }
            return importada;
        }
    }

    void gravarObjeto(String chave, Path temporario) {
        try {
            armazenamento.gravar(chave, temporario, MIME_PDF);
        } catch (FalhaArmazenamento e) {
            throw FalhaFaturas.indisponivel(
                    "ARMAZENAMENTO_INDISPONIVEL",
                    "Não foi possível armazenar o arquivo. Nada foi registrado; tente de novo.");
        }
    }

    static String novaChave() {
        return PREFIXO_CHAVE + UUID.randomUUID();
    }

    private Importada registrar(
            long ator,
            long associadoId,
            long ucId,
            Long lote,
            String nome,
            Copia copia,
            String chave,
            int paginas,
            Lida lida) {
        ResumoUc uc = travarUc(associadoId, ucId);
        Optional<Importada> repetida = emAberto(ator, ucId, copia.sha256());
        if (repetida.isPresent()) {
            return repetida.get();
        }
        Instant agora = clock.instant();
        try {
            jdbc.sql("insert into fatura_importacao (uc_id, lote_id, associado_id, situacao, nome_arquivo, tamanho,"
                            + " sha256, chave_objeto, paginas, uc_no_documento, uc_documento, leitura, dados_extraidos,"
                            + " pendencias_extracao, criado_em, criado_por, atualizado_em) values (:uc, :lote, :associado,"
                            + " 'AGUARDANDO_CONFERENCIA', :nome, :tamanho, :sha, :chave, :paginas, :ucDoc, :ucDocumento,"
                            + " :leitura, :extraidos, :pendencias, :agora, :ator, :agora)")
                    .param("uc", ucId)
                    .param("lote", lote)
                    .param("associado", uc.associadoId())
                    .param("nome", nome)
                    .param("tamanho", copia.tamanho())
                    .param("sha", copia.sha256())
                    .param("chave", chave)
                    .param("paginas", paginas)
                    .param("ucDoc", lida.ucNoDocumento().name())
                    .param("ucDocumento", lida.ucDocumento())
                    .param("leitura", lida.leitura().name())
                    .param("extraidos", json.writeValueAsString(lida.extraidos().canonico()))
                    .param("pendencias", json.writeValueAsString(lida.pendencias()))
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .update();
        } catch (DuplicateKeyException e) {
            // A trava da UC serializa as importações; o índice único é a garantia final.
            return emAberto(ator, ucId, copia.sha256()).orElseThrow(() -> e);
        }
        long id = jdbc.sql("select id from fatura_importacao where chave_objeto = :chave")
                .param("chave", chave)
                .query(Long.class)
                .single();
        evento(id, TipoEvento.IMPORTADA, ator, agora);
        return new Importada(id, false);
    }

    /**
     * Arquivo (SHA-256) já registrado como fatura: recusado, com a fatura existente. Já em aberto nesta UC:
     * a importação existente, com um evento de reenvio. Exige a UC travada pelo chamador.
     */
    Optional<Importada> emAberto(long ator, long ucId, String sha256) {
        Optional<Map<String, Object>> fatura = jdbc
                .sql("select id, uc_id, associado_id, competencia, importacao_id from fatura_concessionaria"
                        + " where sha256 = :sha")
                .param("sha", sha256)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
        if (fatura.isPresent()) {
            Map<String, Object> f = fatura.get();
            long faturaUc = ((Number) f.get("uc_id")).longValue();
            Map<String, Object> extras = new LinkedHashMap<>();
            extras.put("faturaId", ((Number) f.get("id")).longValue());
            extras.put("ucId", faturaUc);
            extras.put("associadoId", ((Number) f.get("associado_id")).longValue());
            extras.put("importacaoId", ((Number) f.get("importacao_id")).longValue());
            extras.put("competencia", f.get("competencia"));
            throw FalhaFaturas.conflito(
                    "FATURA_JA_IMPORTADA",
                    faturaUc == ucId
                            ? "Este arquivo já foi registrado como fatura desta UC. Nada foi sobrescrito."
                            : "Este arquivo já foi registrado como fatura de outra UC. Nada foi registrado.",
                    extras);
        }
        Optional<Long> aberta = jdbc.sql("select id from fatura_importacao where uc_id = :uc and sha256 = :sha"
                        + " and situacao in ('AGUARDANDO_CONFERENCIA', 'EM_CONFLITO')")
                .param("uc", ucId)
                .param("sha", sha256)
                .query(Long.class)
                .optional();
        aberta.ifPresent(id -> evento(id, TipoEvento.ARQUIVO_REENVIADO, ator, clock.instant()));
        return aberta.map(id -> new Importada(id, true));
    }

    // ------------------------------------------------------------------ confirmação e descarte

    /** Resultado da confirmação. */
    public sealed interface Confirmacao permits Registrada, EmConflito {}

    public record Registrada(long faturaId) implements Confirmacao {}

    /**
     * Já existe fatura da mesma UC e competência: a importação ficou EM_CONFLITO (gravado) e a existente
     * não mudou. {@code divergencias} vazia significa mesmos dados em outro arquivo.
     */
    public record EmConflito(
            long faturaExistenteId, String identificadorExistente, long versao, List<Divergencia> divergencias)
            implements Confirmacao {}

    public Confirmacao confirmar(
            long ator, long associadoId, long ucId, long importacaoId, long versao, DadosFatura informados) {
        return transacao.execute(status -> {
            ResumoUc uc = travarUc(associadoId, ucId);
            Map<String, Object> importacao = travarImportacao(ucId, importacaoId);
            exigirEmAberto(importacao, versao);
            exigirUcConferida(uc, importacao, importacaoId);
            Instant agora = clock.instant();
            String conferidos = json.writeValueAsString(informados.canonico());
            Optional<Faturas.Fatura> existente =
                    ConsultaFaturas.daCompetencia(jdbc, json, ucId, informados.competencia());
            if (existente.isPresent()) {
                Faturas.Fatura f = existente.get();
                List<Divergencia> divergencias = informados.divergenciasDe(f.dados());
                long novaVersao = versao + 1;
                jdbc.sql("update fatura_importacao set situacao = 'EM_CONFLITO', dados_conferidos = :conferidos,"
                                + " fatura_conflito_id = :fatura, divergencias = :divergencias, atualizado_em = :agora,"
                                + " versao = :nova where id = :id")
                        .param("conferidos", conferidos)
                        .param("fatura", f.id())
                        .param("divergencias", json.writeValueAsString(divergencias))
                        .param("agora", Timestamp.from(agora))
                        .param("nova", novaVersao)
                        .param("id", importacaoId)
                        .update();
                evento(importacaoId, TipoEvento.CONFLITO_DETECTADO, ator, agora);
                return new EmConflito(f.id(), f.identificador(), novaVersao, divergencias);
            }
            DadosFatura extraidos = ConsultaFaturas.dados(json, (String) importacao.get("dados_extraidos"));
            long faturaId = inserirFatura(ator, uc, importacao, informados, extraidos, agora);
            jdbc.sql("update fatura_importacao set situacao = 'CONFIRMADA', fatura_id = :fatura,"
                            + " dados_conferidos = :conferidos, fatura_conflito_id = null, divergencias = null,"
                            + " atualizado_em = :agora, encerrado_em = :agora, encerrado_por = :ator, versao = versao + 1"
                            + " where id = :id")
                    .param("fatura", faturaId)
                    .param("conferidos", conferidos)
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .param("id", importacaoId)
                    .update();
            evento(importacaoId, TipoEvento.FATURA_REGISTRADA, ator, agora);
            return new Registrada(faturaId);
        });
    }

    private long inserirFatura(
            long ator,
            ResumoUc uc,
            Map<String, Object> importacao,
            DadosFatura dados,
            DadosFatura extraidos,
            Instant agora) {
        return inserirFatura(ator, uc, importacao, dados, extraidos, agora, 1, true);
    }

    private long inserirFatura(
            long ator,
            ResumoUc uc,
            Map<String, Object> importacao,
            DadosFatura dados,
            DadosFatura extraidos,
            Instant agora,
            int versaoDocumento,
            boolean conferida) {
        String sha = (String) importacao.get("sha256");
        try {
            jdbc.sql("insert into fatura_concessionaria (uc_id, associado_id, origem, concessionaria, competencia,"
                            + " versao_documento, conferencia, valor_conta, vencimento, leitura_inicio, leitura_fim,"
                            + " consumo_kwh, energia_compensada_kwh, tarifa_kwh, origem_dados, importacao_id, sha256, registrada_em,"
                            + " registrada_por) values (:uc, :associado, 'ARQUIVO', :concessionaria, :competencia,"
                            + " :versaoDocumento, :conferencia, :valor, :vencimento, :inicio, :fim, :consumo, :compensada,"
                            + " :tarifa, :origem, :importacao, :sha, :agora, :ator)")
                    .param("versaoDocumento", versaoDocumento)
                    .param("conferencia", conferida ? "CONFERIDA" : "PENDENTE")
                    .param("uc", uc.id())
                    .param("associado", uc.associadoId())
                    .param("concessionaria", uc.concessionaria())
                    .param("competencia", dados.competencia().toString())
                    .param("valor", dados.valorConta())
                    .param("vencimento", dados.vencimento())
                    .param("inicio", dados.leituraInicio())
                    .param("fim", dados.leituraFim())
                    .param("consumo", dados.consumoKwh())
                    .param("compensada", dados.energiaCompensadaKwh())
                    .param("tarifa", dados.tarifaKwh())
                    .param("origem", json.writeValueAsString(origem(dados, extraidos, importacao)))
                    .param("importacao", ((Number) importacao.get("id")).longValue())
                    .param("sha", sha)
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .update();
        } catch (DuplicateKeyException e) {
            // Com a UC travada, o esperado é só o SHA-256 repetir (o mesmo arquivo confirmado em outra UC);
            // a competência repetida já virou conflito acima, e o índice é só a garantia final.
            boolean mesmoArquivo = jdbc.sql("select count(*) from fatura_concessionaria where sha256 = :sha")
                            .param("sha", sha)
                            .query(Long.class)
                            .single()
                    > 0;
            if (mesmoArquivo) {
                throw FalhaFaturas.conflito(
                        "FATURA_JA_IMPORTADA",
                        "Este arquivo já foi registrado como fatura de outra UC. Nada foi registrado.",
                        null);
            }
            throw FalhaFaturas.conflitoConcorrente();
        }
        long faturaId = jdbc.sql("select id from fatura_concessionaria where importacao_id = :importacao")
                .param("importacao", ((Number) importacao.get("id")).longValue())
                .query(Long.class)
                .single();
        if (conferida) {
            // A confirmação da importação é a conferência dos dados (quem registra confere).
            jdbc.sql("update fatura_concessionaria set conferida_em = :agora, conferida_por = :ator where id = :id")
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .param("id", faturaId)
                    .update();
            eventoFatura(jdbc, faturaId, Faturas.TipoEventoFatura.REGISTRADA, ator, agora);
        }
        return faturaId;
    }

    static void eventoFatura(JdbcClient jdbc, long fatura, Faturas.TipoEventoFatura tipo, long ator, Instant agora) {
        jdbc.sql("insert into fatura_registro_evento (fatura_id, tipo, autor_usuario_id, ocorrido_em)"
                        + " values (:fatura, :tipo, :ator, :agora)")
                .param("fatura", fatura)
                .param("tipo", tipo.name())
                .param("ator", ator)
                .param("agora", Timestamp.from(agora))
                .update();
    }

    /** Origem de cada campo e da UC: lida no campo da fatura ({@code EXTRAIDO}) ou informada pelo operador. */
    private static Map<String, Faturas.Origem> origem(
            DadosFatura dados, DadosFatura extraidos, Map<String, Object> importacao) {
        Map<String, Faturas.Origem> origem = new LinkedHashMap<>(dados.origemDiante(extraidos));
        origem.put(
                "numeroUc",
                importacao.get("uc_informada") == null ? Faturas.Origem.EXTRAIDO : Faturas.Origem.INFORMADO);
        return origem;
    }

    /** Caracteres aceitos na UC informada, os mesmos do número da UC no cadastro. */
    private static final Pattern UC_INFORMADA = Pattern.compile("[0-9A-Z./-]{1,40}");

    /**
     * Identificação manual da UC, só quando a leitura não identificou o campo "Número da UC"
     * ({@code NAO_IDENTIFICADA}): o operador informa a UC como impressa no original e ela precisa
     * corresponder à UC selecionada pela mesma comparação da leitura (só pontos e hífen são ignorados; zeros
     * à esquerda contam). Registra o valor, o autor e o instante. Se a leitura identificou outra UC, nada
     * a substitui.
     */
    public void identificarUc(
            long ator, long associadoId, long ucId, long importacaoId, long versao, String ucImpressa) {
        String informada = ucImpressa == null ? "" : ucImpressa.strip().toUpperCase(Locale.ROOT);
        if (informada.isEmpty()) {
            throw FalhaFaturas.camposInvalidos(Map.of("ucImpressa", "Informe o número da UC como impresso na fatura."));
        }
        if (!UC_INFORMADA.matcher(informada).matches()) {
            throw FalhaFaturas.camposInvalidos(
                    Map.of("ucImpressa", "Use só letras, dígitos, ponto, hífen e barra, como na fatura (até 40)."));
        }
        transacao.executeWithoutResult(status -> {
            ResumoUc uc = travarUc(associadoId, ucId);
            Map<String, Object> importacao = travarImportacao(ucId, importacaoId);
            exigirEmAberto(importacao, versao);
            switch (UcNoDocumento.valueOf((String) importacao.get("uc_no_documento"))) {
                case ENCONTRADA ->
                    throw FalhaFaturas.conflito(
                            "UC_JA_CONFERIDA",
                            "A UC desta fatura já foi conferida pelo campo Número da UC; não é preciso informá-la.",
                            Map.of("importacaoId", importacaoId));
                case NAO_ENCONTRADA ->
                    throw FalhaFaturas.conflito(
                            "UC_DIVERGENTE",
                            "O campo Número da UC da fatura traz " + importacao.get("uc_documento")
                                    + ", diferente da UC " + uc.numero() + "; a identificação manual não substitui a"
                                    + " leitura. Nada foi registrado; descarte esta importação e importe na UC correta.",
                            Map.of("importacaoId", importacaoId));
                case NAO_IDENTIFICADA -> {}
            }
            if (importacao.get("uc_informada") != null) {
                throw FalhaFaturas.conflito(
                        "UC_JA_CONFERIDA",
                        "A UC desta fatura já foi informada e conferida.",
                        Map.of("importacaoId", importacaoId));
            }
            if (!LayoutEnergisaMs.mesmaUc(informada, uc.numero())) {
                throw FalhaFaturas.conflito(
                        "UC_DIVERGENTE",
                        "A UC informada (" + informada + ") é diferente da UC selecionada (" + uc.numero() + "). Nada"
                                + " foi registrado; confira o original ou importe a fatura na UC correta.",
                        Map.of("importacaoId", importacaoId));
            }
            Instant agora = clock.instant();
            jdbc.sql("update fatura_importacao set uc_informada = :informada, uc_informada_por = :ator,"
                            + " uc_informada_em = :agora, atualizado_em = :agora, versao = versao + 1 where id = :id")
                    .param("informada", informada)
                    .param("ator", ator)
                    .param("agora", Timestamp.from(agora))
                    .param("id", importacaoId)
                    .update();
            evento(importacaoId, TipoEvento.UC_IDENTIFICADA_MANUALMENTE, ator, agora);
        });
    }

    /** Encerra a importação em aberto sem registrar fatura. O arquivo original é preservado. */
    public void descartar(long ator, long associadoId, long ucId, long importacaoId, long versao, String motivo) {
        String motivoLimpo = motivo == null || motivo.isBlank() ? null : motivo.strip();
        if (motivoLimpo != null && motivoLimpo.length() > TAMANHO_MAXIMO_MOTIVO) {
            throw FalhaFaturas.camposInvalidos(
                    Map.of("motivo", "Use no máximo " + TAMANHO_MAXIMO_MOTIVO + " caracteres no motivo."));
        }
        transacao.executeWithoutResult(status -> {
            travarUc(associadoId, ucId);
            Map<String, Object> importacao = travarImportacao(ucId, importacaoId);
            exigirEmAberto(importacao, versao);
            Instant agora = clock.instant();
            jdbc.sql("update fatura_importacao set situacao = 'DESCARTADA', motivo_descarte = :motivo,"
                            + " atualizado_em = :agora, encerrado_em = :agora, encerrado_por = :ator, versao = versao + 1"
                            + " where id = :id")
                    .param("motivo", motivoLimpo)
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .param("id", importacaoId)
                    .update();
            evento(importacaoId, TipoEvento.DESCARTADA, ator, agora);
        });
    }

    /**
     * Importação em conflito vira a nova versão (segunda via) da fatura da mesma UC e competência (decisão
     * provisória de 06/12/2026): a vigente passa a substituída e é preservada; a nova fica com a conferência
     * PENDENTE, separada do registro. Os dados são os conferidos na confirmação que gerou o conflito.
     */
    public long registrarSegundaVia(long ator, long associadoId, long ucId, long importacaoId, long versao) {
        return transacao.execute(status -> {
            ResumoUc uc = travarUc(associadoId, ucId);
            Map<String, Object> importacao = travarImportacao(ucId, importacaoId);
            exigirEmAberto(importacao, versao);
            if (!Situacao.EM_CONFLITO.name().equals(importacao.get("situacao"))) {
                throw FalhaFaturas.conflito(
                        "IMPORTACAO_SEM_CONFLITO",
                        "Só a importação em conflito com uma fatura registrada pode virar segunda via.",
                        Map.of("importacaoId", importacaoId));
            }
            exigirUcConferida(uc, importacao, importacaoId);
            DadosFatura conferidos = ConsultaFaturas.dados(json, (String) importacao.get("dados_conferidos"));
            Faturas.Fatura vigente = ConsultaFaturas.daCompetencia(jdbc, json, ucId, conferidos.competencia())
                    .orElseThrow(FalhaFaturas::conflitoConcorrente);
            Instant agora = clock.instant();
            jdbc.sql("update fatura_concessionaria set vigente = false, versao = versao + 1 where id = :id")
                    .param("id", vigente.id())
                    .update();
            DadosFatura extraidos = ConsultaFaturas.dados(json, (String) importacao.get("dados_extraidos"));
            long nova = inserirFatura(
                    ator, uc, importacao, conferidos, extraidos, agora, vigente.versaoDocumento() + 1, false);
            jdbc.sql("update fatura_concessionaria set substituida_por = :nova where id = :id")
                    .param("nova", nova)
                    .param("id", vigente.id())
                    .update();
            jdbc.sql(
                            "update fatura_importacao set situacao = 'CONFIRMADA', fatura_id = :fatura, atualizado_em = :agora,"
                                    + " encerrado_em = :agora, encerrado_por = :ator, versao = versao + 1 where id = :id")
                    .param("fatura", nova)
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .param("id", importacaoId)
                    .update();
            evento(importacaoId, TipoEvento.SEGUNDA_VIA_REGISTRADA, ator, agora);
            eventoFatura(jdbc, nova, Faturas.TipoEventoFatura.SEGUNDA_VIA_REGISTRADA, ator, agora);
            eventoFatura(jdbc, vigente.id(), Faturas.TipoEventoFatura.SUBSTITUIDA, ator, agora);
            eventos.publishEvent(new br.com.emconta.faturamento.FaturaSubstituida(
                    vigente.id(), nova, ucId, conferidos.competencia().toString()));
            return nova;
        });
    }

    /**
     * Lê de novo o original guardado da importação em aberto (decisão provisória: reprocessar refaz a extração e
     * a conferência da UC pelo campo, mas não muda o que o operador já informou; a UC informada só vale se a
     * leitura continuar sem identificar o campo).
     */
    public void reprocessar(long ator, long associadoId, long ucId, long importacaoId, long versao) {
        Path temporario = null;
        try {
            transacao.executeWithoutResult(status -> {
                travarUc(associadoId, ucId);
                exigirEmAberto(travarImportacao(ucId, importacaoId), versao);
            });
            String chave = jdbc.sql("select chave_objeto from fatura_importacao where id = :id")
                    .param("id", importacaoId)
                    .query(String.class)
                    .single();
            temporario = Files.createTempFile("emconta-fatura-", ".tmp");
            baixar(chave, temporario);
            LeituraPdf.Resultado leitura;
            try {
                leitura = LeituraPdf.ler(temporario, propriedades.maximoPaginas());
            } catch (LeituraPdf.Invalido e) {
                throw FalhaFaturas.arquivoInvalido(e.getMessage());
            }
            transacao.executeWithoutResult(status -> {
                ResumoUc uc = travarUc(associadoId, ucId);
                Map<String, Object> importacao = travarImportacao(ucId, importacaoId);
                exigirEmAberto(importacao, versao);
                Lida lida = lida(leitura, uc);
                boolean manterInformada = lida.ucNoDocumento() == UcNoDocumento.NAO_IDENTIFICADA;
                Instant agora = clock.instant();
                jdbc.sql("update fatura_importacao set uc_no_documento = :ucDoc, uc_documento = :ucDocumento,"
                                + " leitura = :leitura, dados_extraidos = :extraidos, pendencias_extracao = :pendencias,"
                                + (manterInformada
                                        ? ""
                                        : " uc_informada = null, uc_informada_por = null, uc_informada_em = null,")
                                + " atualizado_em = :agora, versao = versao + 1 where id = :id")
                        .param("ucDoc", lida.ucNoDocumento().name())
                        .param("ucDocumento", lida.ucDocumento())
                        .param("leitura", lida.leitura().name())
                        .param(
                                "extraidos",
                                json.writeValueAsString(lida.extraidos().canonico()))
                        .param("pendencias", json.writeValueAsString(lida.pendencias()))
                        .param("agora", Timestamp.from(agora))
                        .param("id", importacaoId)
                        .update();
                evento(importacaoId, TipoEvento.REPROCESSADA, ator, agora);
            });
        } catch (IOException e) {
            throw FalhaFaturas.indisponivel(
                    "ARMAZENAMENTO_INDISPONIVEL", "Não foi possível ler o original guardado. Tente de novo.");
        } finally {
            apagar(temporario);
        }
    }

    /** Copia o objeto guardado para o temporário. */
    void baixar(String chave, Path destino) throws IOException {
        Optional<ArmazenamentoObjetos.Objeto> objeto;
        try {
            objeto = armazenamento.abrir(chave, null);
        } catch (FalhaArmazenamento e) {
            throw FalhaFaturas.indisponivel(
                    "ARMAZENAMENTO_INDISPONIVEL", "Não foi possível ler o original guardado. Tente de novo.");
        }
        try (ArmazenamentoObjetos.Objeto o = objeto.orElseThrow(() -> FalhaFaturas.indisponivel(
                        "ARQUIVO_INDISPONIVEL", "O original desta fatura não está no armazenamento."));
                OutputStream saida = Files.newOutputStream(destino)) {
            o.conteudo().transferTo(saida);
        }
    }

    /**
     * Lê os campos pelo layout reconhecido e confere a UC pelo campo "Número da UC". Layout não reconhecido
     * ou campo não lido: {@code NAO_IDENTIFICADA}, sem extrair nada.
     */
    static Lida lida(LeituraPdf.Resultado leitura, ResumoUc uc) {
        Optional<LayoutEnergisaMs.Extracao> extracao = LayoutEnergisaMs.ler(leitura.segmentos());
        if (extracao.isEmpty()) {
            return new Lida(
                    UcNoDocumento.NAO_IDENTIFICADA,
                    null,
                    Faturas.Leitura.LAYOUT_NAO_HOMOLOGADO,
                    DadosFatura.VAZIO,
                    Map.of());
        }
        LayoutEnergisaMs.Extracao e = extracao.get();
        UcNoDocumento conferencia = e.numeroUc() == null
                ? UcNoDocumento.NAO_IDENTIFICADA
                : LayoutEnergisaMs.mesmaUc(e.numeroUc(), uc.numero())
                        ? UcNoDocumento.ENCONTRADA
                        : UcNoDocumento.NAO_ENCONTRADA;
        return new Lida(conferencia, e.numeroUc(), Faturas.Leitura.ENERGISA_MS_DANF3E, e.dados(), e.pendencias());
    }

    /** Só a fatura cujo campo "Número da UC" corresponde à UC selecionada pode ser registrada. */
    private static void exigirUcConferida(ResumoUc uc, Map<String, Object> importacao, long importacaoId) {
        String noCampo = (String) importacao.get("uc_documento");
        switch (UcNoDocumento.valueOf((String) importacao.get("uc_no_documento"))) {
            case ENCONTRADA -> {}
            case NAO_ENCONTRADA ->
                throw FalhaFaturas.conflito(
                        "UC_DIVERGENTE",
                        (noCampo == null
                                        ? "O número da UC " + uc.numero() + " não aparece no documento"
                                        : "O campo Número da UC da fatura traz " + noCampo + ", diferente da UC "
                                                + uc.numero())
                                + ": a fatura não corresponde à UC selecionada. Nada foi registrado; descarte esta"
                                + " importação e importe na UC correta.",
                        Map.of("importacaoId", importacaoId));
            case NAO_IDENTIFICADA -> {
                if (importacao.get("uc_informada") == null) {
                    throw FalhaFaturas.conflito(
                            "UC_NAO_IDENTIFICADA",
                            "O campo Número da UC não pôde ser lido nesta fatura (layout não reconhecido ou fora do"
                                    + " formato homologado). Confira o original e informe a UC impressa antes de"
                                    + " confirmar. Nada foi registrado.",
                            Map.of("importacaoId", importacaoId));
                }
            }
        }
    }

    ResumoUc travarUc(long associadoId, long ucId) {
        return ConsultaFaturas.daRota(ucs.travar(ucId), associadoId);
    }

    private Map<String, Object> travarImportacao(long ucId, long importacaoId) {
        return jdbc
                .sql(
                        "select id, situacao, versao, uc_no_documento, uc_documento, uc_informada, sha256, dados_extraidos,"
                                + " dados_conferidos, fatura_id"
                                + " from fatura_importacao where id = :id and uc_id = :uc for update")
                .param("id", importacaoId)
                .param("uc", ucId)
                .query()
                .listOfRows()
                .stream()
                .findFirst()
                .orElseThrow(ConsultaFaturas::importacaoNaoEncontrada);
    }

    private static void exigirEmAberto(Map<String, Object> importacao, long versao) {
        Situacao situacao = Situacao.valueOf((String) importacao.get("situacao"));
        if (situacao == Situacao.CONFIRMADA) {
            throw FalhaFaturas.conflito(
                    "IMPORTACAO_JA_CONFIRMADA",
                    "Esta importação já foi confirmada e a fatura está registrada.",
                    Map.of("faturaId", ((Number) importacao.get("fatura_id")).longValue()));
        }
        if (situacao == Situacao.DESCARTADA) {
            throw FalhaFaturas.conflito("IMPORTACAO_DESCARTADA", "Esta importação foi descartada.", null);
        }
        if (((Number) importacao.get("versao")).longValue() != versao) {
            throw FalhaFaturas.conflitoConcorrente();
        }
    }

    private void evento(long importacao, TipoEvento tipo, long ator, Instant agora) {
        jdbc.sql("insert into fatura_evento (importacao_id, tipo, autor_usuario_id, ocorrido_em)"
                        + " values (:importacao, :tipo, :ator, :agora)")
                .param("importacao", importacao)
                .param("tipo", tipo.name())
                .param("ator", ator)
                .param("agora", Timestamp.from(agora))
                .update();
    }

    // ------------------------------------------------------------------ arquivo

    Copia copiar(InputStream origem, Path destino, long limite) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        byte[] inicio = new byte[JANELA_CABECALHO];
        int noInicio = 0;
        long total = 0;
        byte[] bloco = new byte[64 * 1024];
        try (InputStream entrada = origem;
                OutputStream saida = Files.newOutputStream(destino)) {
            int lidos;
            while ((lidos = entrada.read(bloco)) != -1) {
                total += lidos;
                if (total > limite) {
                    throw FalhaFaturas.arquivoMuitoGrande(
                            "Arquivo acima do limite de " + (limite / (1024 * 1024)) + " MB.");
                }
                if (noInicio < inicio.length) {
                    int copiar = Math.min(lidos, inicio.length - noInicio);
                    System.arraycopy(bloco, 0, inicio, noInicio, copiar);
                    noInicio += copiar;
                }
                digest.update(bloco, 0, lidos);
                saida.write(bloco, 0, lidos);
            }
        }
        return new Copia(total, HexFormat.of().formatHex(digest.digest()), contem(inicio, noInicio, CABECALHO_PDF));
    }

    private static boolean contem(byte[] dados, int tamanho, byte[] procurado) {
        for (int i = 0; i + procurado.length <= tamanho; i++) {
            int j = 0;
            while (j < procurado.length && dados[i + j] == procurado[j]) {
                j++;
            }
            if (j == procurado.length) {
                return true;
            }
        }
        return false;
    }

    /**
     * Nome para exibir e para o {@code Content-Disposition}: sem diretórios, caracteres de controle,
     * reservados nem marcas de direção de texto; até 120 caracteres, preservando a extensão. Nunca é usado
     * como caminho de armazenamento. Vazio depois da limpeza: nulo.
     */
    static String nomeSeguro(String original) {
        if (original == null) {
            return null;
        }
        int barra = Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\'));
        String nome = barra >= 0 ? original.substring(barra + 1) : original;
        nome = PROIBIDOS_NO_NOME
                .matcher(nome)
                .replaceAll("_")
                .replaceAll("\\s+", " ")
                .strip();
        while (nome.startsWith(".")) {
            nome = nome.substring(1);
        }
        if (nome.isBlank()) {
            return null;
        }
        if (nome.length() > TAMANHO_MAXIMO_NOME) {
            nome = nome.substring(0, TAMANHO_MAXIMO_NOME - 4) + ".pdf";
        }
        return nome;
    }

    void removerObjeto(String chave) {
        try {
            armazenamento.remover(chave);
        } catch (RuntimeException e) {
            log.warn(
                    "Faturas: objeto não registrado ficou no armazenamento ({})",
                    e.getClass().getSimpleName());
        }
    }

    static void apagar(Path temporario) {
        if (temporario == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporario);
        } catch (IOException ignorada) {
            // temporário do sistema
        }
    }
}

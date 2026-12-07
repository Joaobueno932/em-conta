package br.com.emconta.faturamento.faturas;

import br.com.emconta.associados.UnidadesConsumidoras;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.faturamento.ImportacaoFaturaComErro;
import br.com.emconta.faturamento.faturas.ImportacoesFatura.ArquivoEnviado;
import br.com.emconta.faturamento.faturas.ImportacoesFatura.Copia;
import br.com.emconta.faturamento.faturas.ImportacoesFatura.Importada;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Importação em lote (decisão provisória de 06/12/2026): vários PDFs num envio, cada arquivo com o seu estado. Cada
 * arquivo é tratado sozinho (a falha de um não desfaz os outros): conferido como PDF, lido, e a UC é localizada pelo
 * campo "Número da UC" no cadastro. Achou uma UC só: abre a importação dela, que segue para a conferência como a
 * importação pela UC. Não achou (layout não reconhecido, campo não lido, nenhuma ou mais de uma UC com o número):
 * {@code UC_NAO_LOCALIZADA}, com o original guardado, até alguém ligar o arquivo a uma UC ou tentar localizar de novo
 * depois de cadastrar a UC. Arquivos com falha ou sem UC geram a notificação "importação de fatura com erro" para
 * quem enviou.
 */
@Service
public class LotesFatura {

    /** Limite técnico do envio, provisório como os demais limites de importação. */
    public static final int MAXIMO_ARQUIVOS = 20;

    public enum SituacaoArquivo {
        IMPORTADO,
        /** O mesmo arquivo já estava em aberto na UC: é a importação existente. */
        REPETIDO,
        /** O arquivo já originou uma fatura registrada; nada foi feito. */
        JA_REGISTRADO,
        UC_NAO_LOCALIZADA,
        FALHA
    }

    public record Arquivo(
            long id,
            int ordem,
            String nomeArquivo,
            SituacaoArquivo situacao,
            String mensagem,
            String ucDocumento,
            Long importacaoId,
            Long ucId,
            Long associadoId,
            long versao) {}

    public record Lote(long id, Instant criadoEm, long criadoPor, List<Arquivo> arquivos) {}

    private final JdbcClient jdbc;
    private final ImportacoesFatura importacoes;
    private final UnidadesConsumidoras ucs;
    private final FaturasProperties propriedades;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final TransactionTemplate transacao;

    LotesFatura(
            JdbcClient jdbc,
            ImportacoesFatura importacoes,
            UnidadesConsumidoras ucs,
            FaturasProperties propriedades,
            ApplicationEventPublisher eventos,
            Clock clock,
            PlatformTransactionManager transacoes) {
        this.jdbc = jdbc;
        this.importacoes = importacoes;
        this.ucs = ucs;
        this.propriedades = propriedades;
        this.eventos = eventos;
        this.clock = clock;
        this.transacao = new TransactionTemplate(transacoes);
        this.transacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Lote importar(long ator, List<ArquivoEnviado> arquivos) {
        if (arquivos.isEmpty()) {
            throw FalhaFaturas.arquivoInvalido("Envie ao menos um arquivo PDF.");
        }
        if (arquivos.size() > MAXIMO_ARQUIVOS) {
            throw FalhaFaturas.arquivoInvalido("Envie no máximo " + MAXIMO_ARQUIVOS + " arquivos por vez.");
        }
        Instant agora = clock.instant();
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        transacao.executeWithoutResult(
                status -> jdbc.sql("insert into fatura_lote (criado_em, criado_por) values (:agora, :ator)")
                        .param("agora", Timestamp.from(agora))
                        .param("ator", ator)
                        .update(chave));
        long lote = chave.getKey().longValue();
        int ordem = 0;
        for (ArquivoEnviado arquivo : arquivos) {
            ordem++;
            processar(ator, lote, ordem, arquivo);
        }
        Lote resultado = lote(lote);
        long comErro = resultado.arquivos().stream()
                .filter(a -> a.situacao() == SituacaoArquivo.FALHA || a.situacao() == SituacaoArquivo.UC_NAO_LOCALIZADA)
                .count();
        if (comErro > 0) {
            transacao.executeWithoutResult(status ->
                    eventos.publishEvent(new ImportacaoFaturaComErro(lote, ator, (int) comErro, arquivos.size())));
        }
        return resultado;
    }

    private void processar(long ator, long lote, int ordem, ArquivoEnviado arquivo) {
        String nome = ImportacoesFatura.nomeSeguro(arquivo.nomeOriginal());
        String nomeExibido = nome == null ? "arquivo-" + ordem + ".pdf" : nome;
        if (nome == null
                || !nome.toLowerCase(Locale.ROOT).endsWith(".pdf")
                || !ImportacoesFatura.MIME_PDF.equals(arquivo.mimeDeclarado())) {
            registrar(lote, ordem, nomeExibido, SituacaoArquivo.FALHA, "Não é um arquivo PDF.", null, null, null, null);
            return;
        }
        Path temporario = null;
        try {
            temporario = Files.createTempFile("emconta-lote-", ".tmp");
            Copia copia = importacoes.copiar(
                    arquivo.conteudo(), temporario, propriedades.limiteArquivo().toBytes());
            if (copia.tamanho() == 0 || !copia.cabecalhoPdf()) {
                registrar(
                        lote,
                        ordem,
                        nome,
                        SituacaoArquivo.FALHA,
                        "O conteúdo do arquivo não é um PDF.",
                        copia,
                        null,
                        null,
                        null);
                return;
            }
            LeituraPdf.Resultado leitura;
            try {
                leitura = LeituraPdf.ler(temporario, propriedades.maximoPaginas());
            } catch (LeituraPdf.Invalido e) {
                registrar(lote, ordem, nome, SituacaoArquivo.FALHA, e.getMessage(), copia, null, null, null);
                return;
            }
            String numero = LayoutEnergisaMs.ler(leitura.segmentos())
                    .map(LayoutEnergisaMs.Extracao::numeroUc)
                    .orElse(null);
            List<ResumoUc> candidatas = numero == null ? List.of() : ucs.porNumero(numero);
            if (candidatas.size() != 1) {
                String chave = ImportacoesFatura.novaChave();
                importacoes.gravarObjeto(chave, temporario);
                registrar(
                        lote,
                        ordem,
                        nome,
                        SituacaoArquivo.UC_NAO_LOCALIZADA,
                        motivoSemUc(numero, candidatas),
                        copia,
                        chave,
                        numero,
                        null);
                return;
            }
            importarNaUc(ator, lote, ordem, nome, temporario, copia, leitura, candidatas.getFirst(), numero, null);
        } catch (FalhaFaturas e) {
            registrar(lote, ordem, nome, SituacaoArquivo.FALHA, e.getMessage(), null, null, null, null);
        } catch (IOException e) {
            registrar(
                    lote,
                    ordem,
                    nome,
                    SituacaoArquivo.FALHA,
                    "Não foi possível receber o arquivo.",
                    null,
                    null,
                    null,
                    null);
        } finally {
            ImportacoesFatura.apagar(temporario);
        }
    }

    private void importarNaUc(
            long ator,
            long lote,
            int ordem,
            String nome,
            Path temporario,
            Copia copia,
            LeituraPdf.Resultado leitura,
            ResumoUc uc,
            String numero,
            Long arquivoExistente) {
        String chaveExistente = arquivoExistente == null ? null : chaveDoArquivo(arquivoExistente);
        try {
            Optional<Importada> aberta = transacao.execute(status -> {
                importacoes.travarUc(uc.associadoId(), uc.id());
                return importacoes.emAberto(ator, uc.id(), copia.sha256());
            });
            Importada importada = aberta.isPresent()
                    ? aberta.get()
                    : importacoes.importarLido(ator, uc, lote, nome, temporario, copia, leitura, chaveExistente);
            SituacaoArquivo situacao = importada.repetida() ? SituacaoArquivo.REPETIDO : SituacaoArquivo.IMPORTADO;
            String mensagem = importada.repetida() ? "O mesmo arquivo já estava em conferência nesta UC." : null;
            if (arquivoExistente == null) {
                registrar(lote, ordem, nome, situacao, mensagem, copia, null, numero, importada.importacaoId());
            } else {
                atualizar(arquivoExistente, situacao, mensagem, importada.importacaoId());
            }
        } catch (FalhaFaturas e) {
            SituacaoArquivo situacao =
                    "FATURA_JA_IMPORTADA".equals(e.codigo()) ? SituacaoArquivo.JA_REGISTRADO : SituacaoArquivo.FALHA;
            if (arquivoExistente == null) {
                registrar(lote, ordem, nome, situacao, e.getMessage(), copia, null, numero, null);
            } else {
                atualizar(arquivoExistente, situacao, e.getMessage(), null);
            }
        }
    }

    /**
     * Liga o arquivo sem UC localizada a uma UC escolhida pelo operador (ou, sem {@code ucId}, tenta localizar de
     * novo pelo número lido, depois de cadastrar a UC). A leitura continua conferindo a UC pelo campo: um número
     * diferente impede a confirmação na conferência.
     */
    public Arquivo ligarUc(long ator, long loteId, long arquivoId, long versao, Long ucId) {
        Arquivo arquivo = arquivo(loteId, arquivoId);
        if (arquivo.versao() != versao) {
            throw FalhaFaturas.conflitoConcorrente();
        }
        if (arquivo.situacao() != SituacaoArquivo.UC_NAO_LOCALIZADA) {
            throw FalhaFaturas.conflito(
                    "ARQUIVO_JA_TRATADO",
                    "Este arquivo do lote já foi importado ou não pode ser importado.",
                    java.util.Map.of("arquivoId", arquivoId));
        }
        ResumoUc uc;
        if (ucId != null) {
            uc = ucs.obter(ucId)
                    .orElseThrow(() ->
                            FalhaFaturas.naoEncontrado("UC_NAO_ENCONTRADA", "Unidade consumidora não encontrada."));
        } else {
            List<ResumoUc> candidatas =
                    arquivo.ucDocumento() == null ? List.of() : ucs.porNumero(arquivo.ucDocumento());
            if (candidatas.size() != 1) {
                throw FalhaFaturas.conflito(
                        "UC_NAO_LOCALIZADA",
                        motivoSemUc(arquivo.ucDocumento(), candidatas) + " Escolha a UC.",
                        java.util.Map.of("arquivoId", arquivoId));
            }
            uc = candidatas.getFirst();
        }
        Path temporario = null;
        try {
            temporario = Files.createTempFile("emconta-lote-", ".tmp");
            importacoes.baixar(chaveDoArquivo(arquivoId), temporario);
            Copia copia = jdbc.sql("select tamanho, sha256 from fatura_lote_arquivo where id = :id")
                    .param("id", arquivoId)
                    .query((rs, n) -> new Copia(rs.getLong(1), rs.getString(2), true))
                    .single();
            LeituraPdf.Resultado leitura;
            try {
                leitura = LeituraPdf.ler(temporario, propriedades.maximoPaginas());
            } catch (LeituraPdf.Invalido e) {
                throw FalhaFaturas.arquivoInvalido(e.getMessage());
            }
            importarNaUc(
                    ator,
                    loteId,
                    arquivo.ordem(),
                    arquivo.nomeArquivo(),
                    temporario,
                    copia,
                    leitura,
                    uc,
                    arquivo.ucDocumento(),
                    arquivoId);
        } catch (IOException e) {
            throw FalhaFaturas.indisponivel(
                    "ARMAZENAMENTO_INDISPONIVEL", "Não foi possível ler o original guardado. Tente de novo.");
        } finally {
            ImportacoesFatura.apagar(temporario);
        }
        return arquivo(loteId, arquivoId);
    }

    private static String motivoSemUc(String numero, List<ResumoUc> candidatas) {
        if (numero == null) {
            return "O campo Número da UC não foi lido (layout não reconhecido ou fora do formato).";
        }
        return candidatas.isEmpty()
                ? "Nenhuma UC cadastrada com o número " + numero + "."
                : "Mais de uma UC cadastrada com o número " + numero + ".";
    }

    private String chaveDoArquivo(long arquivoId) {
        return jdbc.sql("select chave_objeto from fatura_lote_arquivo where id = :id")
                .param("id", arquivoId)
                .query(String.class)
                .single();
    }

    private void registrar(
            long lote,
            int ordem,
            String nome,
            SituacaoArquivo situacao,
            String mensagem,
            Copia copia,
            String chave,
            String ucDocumento,
            Long importacao) {
        transacao.executeWithoutResult(status -> jdbc.sql(
                        "insert into fatura_lote_arquivo (lote_id, ordem, nome_arquivo, situacao, mensagem, tamanho, sha256,"
                                + " chave_objeto, uc_documento, importacao_id, atualizado_em) values (:lote, :ordem, :nome,"
                                + " :situacao, :mensagem, :tamanho, :sha, :chave, :ucDocumento, :importacao, :agora)")
                .param("lote", lote)
                .param("ordem", ordem)
                .param("nome", nome)
                .param("situacao", situacao.name())
                .param("mensagem", limitar(mensagem))
                .param("tamanho", copia == null ? null : copia.tamanho())
                .param("sha", copia == null ? null : copia.sha256())
                .param("chave", chave)
                .param("ucDocumento", ucDocumento)
                .param("importacao", importacao)
                .param("agora", Timestamp.from(clock.instant()))
                .update());
    }

    private void atualizar(long arquivoId, SituacaoArquivo situacao, String mensagem, Long importacao) {
        transacao.executeWithoutResult(status -> jdbc.sql(
                        "update fatura_lote_arquivo set situacao = :situacao, mensagem = :mensagem, importacao_id = :importacao,"
                                + " atualizado_em = :agora, versao = versao + 1 where id = :id")
                .param("situacao", situacao.name())
                .param("mensagem", limitar(mensagem))
                .param("importacao", importacao)
                .param("agora", Timestamp.from(clock.instant()))
                .param("id", arquivoId)
                .update());
    }

    private static String limitar(String texto) {
        return texto == null || texto.length() <= 300 ? texto : texto.substring(0, 299) + "…";
    }

    public Lote lote(long id) {
        return jdbc.sql("select id, criado_em, criado_por from fatura_lote where id = :id")
                .param("id", id)
                .query((rs, n) -> new Lote(
                        rs.getLong("id"),
                        rs.getTimestamp("criado_em").toInstant(),
                        rs.getLong("criado_por"),
                        arquivos(rs.getLong("id"))))
                .optional()
                .orElseThrow(
                        () -> FalhaFaturas.naoEncontrado("LOTE_NAO_ENCONTRADO", "Lote de faturas não encontrado."));
    }

    private static final String SELECT_ARQUIVO = "select a.id, a.ordem, a.nome_arquivo, a.situacao, a.mensagem,"
            + " a.uc_documento, a.importacao_id, i.uc_id, i.associado_id, a.versao from fatura_lote_arquivo a"
            + " left join fatura_importacao i on i.id = a.importacao_id";

    private List<Arquivo> arquivos(long lote) {
        return new ArrayList<>(jdbc.sql(SELECT_ARQUIVO + " where a.lote_id = :lote order by a.ordem")
                .param("lote", lote)
                .query(LotesFatura::arquivo)
                .list());
    }

    private Arquivo arquivo(long lote, long arquivoId) {
        return jdbc.sql(SELECT_ARQUIVO + " where a.lote_id = :lote and a.id = :id")
                .param("lote", lote)
                .param("id", arquivoId)
                .query(LotesFatura::arquivo)
                .optional()
                .orElseThrow(
                        () -> FalhaFaturas.naoEncontrado("ARQUIVO_NAO_ENCONTRADO", "Arquivo do lote não encontrado."));
    }

    private static Arquivo arquivo(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Arquivo(
                rs.getLong("id"),
                rs.getInt("ordem"),
                rs.getString("nome_arquivo"),
                SituacaoArquivo.valueOf(rs.getString("situacao")),
                rs.getString("mensagem"),
                rs.getString("uc_documento"),
                rs.getObject("importacao_id", Long.class),
                rs.getObject("uc_id", Long.class),
                rs.getObject("associado_id", Long.class),
                rs.getLong("versao"));
    }
}

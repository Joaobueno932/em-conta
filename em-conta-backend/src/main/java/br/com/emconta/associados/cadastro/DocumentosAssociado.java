package br.com.emconta.associados.cadastro;

import br.com.emconta.associados.cadastro.HistoricoCadastro.Diferencas;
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
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Documentos do associado (AT-11/12, NC-04, RV-D, anexos de AD-01): PDF, JPG ou PNG até 10 MB, de um tipo da
 * lista fixa, com descrição opcional e, na conta de energia e no comprovante de titularidade, a UC. O formato
 * é conferido pelo conteúdo, e a extensão precisa corresponder a ele. O arquivo vai para o armazenamento de
 * objetos antes do registro; se o registro falhar, o objeto é removido. A remoção é lógica: o registro e o
 * arquivo continuam guardados. Envio e remoção ficam no histórico do associado, sem o nome do arquivo.
 */
@Service
public class DocumentosAssociado {

    private static final Logger log = LoggerFactory.getLogger(DocumentosAssociado.class);

    /** Limite por arquivo, como no painel de revisão (RV-D); decisão do responsável em 02/12/2026. */
    public static final long LIMITE_BYTES = 10L * 1024 * 1024;

    public static final int TAMANHO_MAXIMO_DESCRICAO = 120;
    static final int TAMANHO_MAXIMO_NOME = 120;

    private static final String PREFIXO_CHAVE = "associados-documentos/";
    private static final int JANELA_CABECALHO = 1024;
    private static final byte[] CABECALHO_PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] CABECALHO_PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] CABECALHO_JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final Pattern PROIBIDOS_NO_NOME = Pattern.compile("[\\p{Cntrl}\\p{Cf}<>:\"/\\\\|?*]");

    private final JdbcClient jdbc;
    private final AssociadoRepository associados;
    private final UnidadeConsumidoraRepository ucs;
    private final HistoricoCadastro historico;
    private final ArmazenamentoObjetos armazenamento;
    private final TransactionTemplate transacao;
    private final PendenciasCadastro pendencias;
    private final Clock clock;

    DocumentosAssociado(
            JdbcClient jdbc,
            AssociadoRepository associados,
            UnidadeConsumidoraRepository ucs,
            HistoricoCadastro historico,
            ArmazenamentoObjetos armazenamento,
            PlatformTransactionManager transacoes,
            PendenciasCadastro pendencias,
            Clock clock) {
        this.pendencias = pendencias;
        this.jdbc = jdbc;
        this.associados = associados;
        this.ucs = ucs;
        this.historico = historico;
        this.armazenamento = armazenamento;
        this.transacao = new TransactionTemplate(transacoes);
        this.clock = clock;
    }

    /** Formatos aceitos, reconhecidos pelo conteúdo; a extensão precisa corresponder. */
    public enum Formato {
        PDF("application/pdf", ".pdf"),
        JPG("image/jpeg", ".jpg", ".jpeg"),
        PNG("image/png", ".png");

        private final String tipoConteudo;
        private final List<String> extensoes;

        Formato(String tipoConteudo, String... extensoes) {
            this.tipoConteudo = tipoConteudo;
            this.extensoes = List.of(extensoes);
        }

        public String tipoConteudo() {
            return tipoConteudo;
        }

        boolean extensaoAceita(String nome) {
            String minusculo = nome.toLowerCase(Locale.ROOT);
            return extensoes.stream().anyMatch(minusculo::endsWith);
        }
    }

    public record Envio(TipoDocumento tipo, String descricao, Long ucId, String nomeOriginal, InputStream conteudo) {}

    public record Documento(
            long id,
            long associadoId,
            Long ucId,
            String ucNumero,
            TipoDocumento tipo,
            String descricao,
            String nomeArquivo,
            Formato formato,
            long tamanho,
            String chave,
            Instant enviadoEm,
            long enviadoPor,
            long versao,
            /** Marcado pela equipe como visível ao cliente no app/portal. */
            boolean visivelCliente) {}

    private record Copia(long tamanho, String sha256, Formato formato) {}

    public Documento enviar(long autor, long associadoId, Envio envio) {
        if (envio.tipo() == null) {
            throw FalhaCadastro.campoInvalido("tipo", "Selecione o tipo do documento.");
        }
        String descricao = Textos.opcional("descricao", envio.descricao(), TAMANHO_MAXIMO_DESCRICAO);
        if (!associados.existsById(associadoId)) {
            throw CadastroAssociados.associadoNaoEncontrado();
        }
        if (envio.ucId() != null) {
            if (!envio.tipo().aceitaUc()) {
                throw FalhaCadastro.campoInvalido(
                        "ucId", "A UC só se aplica à conta de energia e ao comprovante de titularidade.");
            }
            ucs.findById(envio.ucId())
                    .filter(uc -> uc.getAssociadoId() == associadoId)
                    .orElseThrow(CadastroAssociados::ucNaoEncontrada);
        }
        String nome = nomeSeguro(envio.nomeOriginal());
        if (nome == null) {
            throw FalhaCadastro.arquivoInvalido("Envie um arquivo PDF, JPG ou PNG.");
        }
        Path temporario = null;
        try {
            temporario = Files.createTempFile("emconta-documento-", ".tmp");
            Copia copia = copiar(envio.conteudo(), temporario);
            if (copia.tamanho() == 0) {
                throw FalhaCadastro.arquivoInvalido("Arquivo vazio.");
            }
            if (copia.formato() == null || !copia.formato().extensaoAceita(nome)) {
                throw FalhaCadastro.arquivoInvalido(
                        "Envie PDF, JPG ou PNG; a extensão do arquivo precisa corresponder ao conteúdo.");
            }
            if (!armazenamento.configurado()) {
                throw FalhaCadastro.indisponivel(
                        "ARMAZENAMENTO_NAO_CONFIGURADO", "O armazenamento de arquivos não está configurado.");
            }
            String chave = PREFIXO_CHAVE + associadoId + "/" + UUID.randomUUID();
            try {
                armazenamento.gravar(chave, temporario, copia.formato().tipoConteudo());
            } catch (FalhaArmazenamento e) {
                throw FalhaCadastro.indisponivel(
                        "ARMAZENAMENTO_INDISPONIVEL", "Não foi possível armazenar o arquivo. Nada foi registrado.");
            }
            try {
                return transacao.execute(status -> registrar(autor, associadoId, envio, descricao, nome, copia, chave));
            } catch (RuntimeException e) {
                removerObjeto(chave);
                throw e;
            }
        } catch (IOException e) {
            throw FalhaCadastro.indisponivel(
                    "ARQUIVO_NAO_RECEBIDO", "Não foi possível receber o arquivo. Tente de novo.");
        } finally {
            apagar(temporario);
        }
    }

    private Documento registrar(
            long autor, long associadoId, Envio envio, String descricao, String nome, Copia copia, String chave) {
        associados.travar(associadoId).orElseThrow(CadastroAssociados::associadoNaoEncontrado);
        Instant agora = clock.instant();
        jdbc.sql("insert into associado_documento (associado_id, uc_id, tipo, descricao, nome_arquivo, formato,"
                        + " tamanho, sha256, chave_objeto, enviado_em, enviado_por, versao) values (:associado, :uc,"
                        + " :tipo, :descricao, :nome, :formato, :tamanho, :sha, :chave, :agora, :autor, 0)")
                .param("associado", associadoId)
                .param("uc", envio.ucId())
                .param("tipo", envio.tipo().name())
                .param("descricao", descricao)
                .param("nome", nome)
                .param("formato", copia.formato().name())
                .param("tamanho", copia.tamanho())
                .param("sha", copia.sha256())
                .param("chave", chave)
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .update();
        historico.registrar(
                associadoId,
                envio.ucId(),
                null,
                envio.tipo().rotulo(),
                AcaoHistorico.DOCUMENTO_ENVIADO,
                autor,
                new Diferencas().comparar("tipoDocumento", null, envio.tipo().rotulo()));
        pendencias.verificar(associadoId);
        return consultar(" where d.chave_objeto = :chave", "chave", chave).orElseThrow();
    }

    /** Documentos não removidos, do mais recente para o mais antigo. */
    public List<Documento> listar(long associadoId) {
        if (!associados.existsById(associadoId)) {
            throw CadastroAssociados.associadoNaoEncontrado();
        }
        return jdbc.sql(SELECAO + " where d.associado_id = :associado and d.removido_em is null"
                        + " order by d.enviado_em desc, d.id desc")
                .param("associado", associadoId)
                .query(DocumentosAssociado::documento)
                .list();
    }

    public Documento obter(long associadoId, long documentoId) {
        return consultar(" where d.id = :id and d.removido_em is null", "id", documentoId)
                .filter(d -> d.associadoId() == associadoId)
                .orElseThrow(DocumentosAssociado::naoEncontrado);
    }

    public Optional<ArmazenamentoObjetos.Objeto> abrir(Documento documento) {
        return armazenamento.abrir(documento.chave(), null);
    }

    /** Remoção lógica: sai da lista; o registro e o arquivo continuam guardados. */
    public void remover(long autor, long associadoId, long documentoId, long versao) {
        transacao.executeWithoutResult(status -> {
            Documento documento = jdbc.sql(SELECAO + " where d.id = :id and d.removido_em is null for update")
                    .param("id", documentoId)
                    .query(DocumentosAssociado::documento)
                    .optional()
                    .filter(d -> d.associadoId() == associadoId)
                    .orElseThrow(DocumentosAssociado::naoEncontrado);
            if (documento.versao() != versao) {
                throw FalhaCadastro.conflitoConcorrente();
            }
            jdbc.sql("update associado_documento set removido_em = :agora, removido_por = :autor,"
                            + " versao = versao + 1 where id = :id")
                    .param("agora", Timestamp.from(clock.instant()))
                    .param("autor", autor)
                    .param("id", documentoId)
                    .update();
            historico.registrar(
                    associadoId,
                    documento.ucId(),
                    null,
                    documento.tipo().rotulo(),
                    AcaoHistorico.DOCUMENTO_REMOVIDO,
                    autor,
                    new Diferencas().comparar("tipoDocumento", documento.tipo().rotulo(), null));
            pendencias.verificar(associadoId);
        });
    }

    private static final String SELECAO = "select d.id, d.associado_id, d.uc_id, u.numero as uc_numero, d.tipo,"
            + " d.descricao, d.nome_arquivo, d.formato, d.tamanho, d.chave_objeto, d.enviado_em, d.enviado_por,"
            + " d.versao, d.visivel_cliente from associado_documento d left join unidade_consumidora u on u.id = d.uc_id";

    private Optional<Documento> consultar(String filtro, String nome, Object valor) {
        return jdbc.sql(SELECAO + filtro)
                .param(nome, valor)
                .query(DocumentosAssociado::documento)
                .optional();
    }

    private static Documento documento(ResultSet rs, int linha) throws SQLException {
        return new Documento(
                rs.getLong("id"),
                rs.getLong("associado_id"),
                rs.getObject("uc_id", Long.class),
                rs.getString("uc_numero"),
                TipoDocumento.valueOf(rs.getString("tipo")),
                rs.getString("descricao"),
                rs.getString("nome_arquivo"),
                Formato.valueOf(rs.getString("formato")),
                rs.getLong("tamanho"),
                rs.getString("chave_objeto"),
                rs.getTimestamp("enviado_em").toInstant(),
                rs.getLong("enviado_por"),
                rs.getLong("versao"),
                rs.getBoolean("visivel_cliente"));
    }

    // ------------------------------------------------------------------ arquivo

    private static Copia copiar(InputStream origem, Path destino) throws IOException {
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
                if (total > LIMITE_BYTES) {
                    throw FalhaCadastro.arquivoMuitoGrande("Arquivo acima do limite de 10 MB.");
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
        return new Copia(total, HexFormat.of().formatHex(digest.digest()), formato(inicio, noInicio));
    }

    /** PNG e JPG pela assinatura no início; PDF pelo cabeçalho no primeiro KB, como os leitores aceitam. */
    private static Formato formato(byte[] inicio, int tamanho) {
        if (comeca(inicio, tamanho, CABECALHO_PNG)) {
            return Formato.PNG;
        }
        if (comeca(inicio, tamanho, CABECALHO_JPG)) {
            return Formato.JPG;
        }
        for (int i = 0; i + CABECALHO_PDF.length <= tamanho; i++) {
            if (Arrays.equals(inicio, i, i + CABECALHO_PDF.length, CABECALHO_PDF, 0, CABECALHO_PDF.length)) {
                return Formato.PDF;
            }
        }
        return null;
    }

    private static boolean comeca(byte[] dados, int tamanho, byte[] assinatura) {
        return tamanho >= assinatura.length
                && Arrays.equals(dados, 0, assinatura.length, assinatura, 0, assinatura.length);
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
            int ponto = nome.lastIndexOf('.');
            String extensao = ponto > 0 && nome.length() - ponto <= 5 ? nome.substring(ponto) : "";
            nome = nome.substring(0, TAMANHO_MAXIMO_NOME - extensao.length()) + extensao;
        }
        return nome;
    }

    private void removerObjeto(String chave) {
        try {
            armazenamento.remover(chave);
        } catch (RuntimeException e) {
            log.warn(
                    "Documentos: objeto não registrado ficou no armazenamento ({})",
                    e.getClass().getSimpleName());
        }
    }

    private static void apagar(Path temporario) {
        if (temporario == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporario);
        } catch (IOException e) {
            log.warn(
                    "Documentos: arquivo temporário não apagado ({})",
                    e.getClass().getSimpleName());
        }
    }

    private static FalhaCadastro naoEncontrado() {
        return FalhaCadastro.naoEncontrado("DOCUMENTO_NAO_ENCONTRADO", "Documento não encontrado.");
    }
}

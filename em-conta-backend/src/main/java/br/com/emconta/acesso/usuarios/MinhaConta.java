package br.com.emconta.acesso.usuarios;

import br.com.emconta.acesso.erros.FalhaAcesso;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import br.com.emconta.integracoes.ArmazenamentoObjetos.FalhaArmazenamento;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Dados que o próprio usuário mantém: telefone, foto (no armazenamento de objetos, nunca no banco) e preferências
 * (por ora, o tema). Nome, e-mail e perfis continuam com a administração de usuários.
 */
@Service
public class MinhaConta {

    /** Teto da foto; JPG ou PNG reconhecidos pelo conteúdo. */
    public static final long FOTO_MAXIMA = 2 * 1024 * 1024;

    private static final Pattern NAO_DIGITO = Pattern.compile("\\D");
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    public enum Tema {
        CLARO,
        ESCURO,
        SISTEMA
    }

    public record Conta(long id, String nome, String email, String telefone, Instant fotoAtualizadaEm) {
        public boolean temFoto() {
            return fotoAtualizadaEm != null;
        }
    }

    public record Foto(ArmazenamentoObjetos.Objeto objeto, String tipo) {}

    private final JdbcClient jdbc;
    private final ArmazenamentoObjetos armazenamento;
    private final TransactionTemplate transacao;
    private final Clock clock;

    MinhaConta(
            JdbcClient jdbc, ArmazenamentoObjetos armazenamento, PlatformTransactionManager transacoes, Clock clock) {
        this.jdbc = jdbc;
        this.armazenamento = armazenamento;
        this.transacao = new TransactionTemplate(transacoes);
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Conta conta(long usuarioId) {
        return jdbc.sql("select id, nome, email, telefone, foto_atualizada_em from usuario where id = :id")
                .param("id", usuarioId)
                .query((rs, linha) -> new Conta(
                        rs.getLong("id"),
                        rs.getString("nome"),
                        rs.getString("email"),
                        rs.getString("telefone"),
                        rs.getTimestamp("foto_atualizada_em") == null
                                ? null
                                : rs.getTimestamp("foto_atualizada_em").toInstant()))
                .optional()
                .orElseThrow(FalhaAcesso::usuarioNaoEncontrado);
    }

    /** Telefone com DDD (10 ou 11 dígitos), gravado só com os dígitos; vazio remove. */
    @Transactional
    public Conta alterarTelefone(long usuarioId, String telefone) {
        String digitos = telefone == null ? "" : NAO_DIGITO.matcher(telefone).replaceAll("");
        if (!digitos.isEmpty() && (digitos.length() < 10 || digitos.length() > 11)) {
            throw campo("telefone", "Informe o telefone com DDD (10 ou 11 dígitos).");
        }
        jdbc.sql("update usuario set telefone = :telefone, atualizado_em = :agora where id = :id")
                .param("telefone", digitos.isEmpty() ? null : digitos)
                .param("agora", Timestamp.from(clock.instant()))
                .param("id", usuarioId)
                .update();
        return conta(usuarioId);
    }

    /**
     * Grava a nova foto e só então troca a referência; a anterior é apagada depois. Falha no banco apaga o objeto
     * novo, para não sobrar arquivo órfão.
     */
    public Conta enviarFoto(long usuarioId, InputStream conteudo) {
        if (!armazenamento.configurado()) {
            throw new FalhaAcesso(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "ARMAZENAMENTO_NAO_CONFIGURADO",
                    "O armazenamento de arquivos não está configurado.");
        }
        Path temporario = null;
        try {
            temporario = Files.createTempFile("emconta-foto-", ".tmp");
            long tamanho = copiar(conteudo, temporario);
            if (tamanho == 0) {
                throw campo("arquivo", "Arquivo vazio.");
            }
            String tipo = tipo(temporario);
            if (tipo == null) {
                throw campo("arquivo", "Envie uma imagem JPG ou PNG.");
            }
            String chave = "usuarios/" + usuarioId + "/" + UUID.randomUUID();
            try {
                armazenamento.gravar(chave, temporario, tipo);
            } catch (FalhaArmazenamento e) {
                throw new FalhaAcesso(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "ARMAZENAMENTO_INDISPONIVEL",
                        "Não foi possível armazenar a foto. Nada foi alterado.");
            }
            String anterior;
            try {
                anterior = transacao.execute(status -> trocarFoto(usuarioId, chave, tipo));
            } catch (RuntimeException e) {
                remover(chave);
                throw e;
            }
            remover(anterior);
            return conta(usuarioId);
        } catch (IOException e) {
            throw new FalhaAcesso(
                    HttpStatus.SERVICE_UNAVAILABLE, "ARQUIVO_NAO_RECEBIDO", "Não foi possível receber a foto.");
        } finally {
            if (temporario != null) {
                try {
                    Files.deleteIfExists(temporario);
                } catch (IOException ignorado) {
                    // Arquivo temporário: o sistema operacional limpa.
                }
            }
        }
    }

    public void removerFoto(long usuarioId) {
        String anterior = transacao.execute(status -> trocarFoto(usuarioId, null, null));
        remover(anterior);
    }

    @Transactional(readOnly = true)
    public Optional<Foto> foto(long usuarioId) {
        return jdbc.sql("select foto_chave, foto_tipo from usuario where id = :id and foto_chave is not null")
                .param("id", usuarioId)
                .query((rs, linha) -> new String[] {rs.getString("foto_chave"), rs.getString("foto_tipo")})
                .optional()
                .flatMap(ref -> armazenamento.abrir(ref[0], null).map(objeto -> new Foto(objeto, ref[1])));
    }

    @Transactional(readOnly = true)
    public Optional<Tema> tema(long usuarioId) {
        return jdbc.sql("select valor from usuario_preferencia where usuario_id = :id and chave = 'TEMA'")
                .param("id", usuarioId)
                .query(String.class)
                .optional()
                .flatMap(valor -> Arrays.stream(Tema.values())
                        .filter(t -> t.name().equals(valor))
                        .findFirst());
    }

    @Transactional
    public Tema definirTema(long usuarioId, Tema tema) {
        if (tema == null) {
            throw campo("tema", "Escolha o tema: CLARO, ESCURO ou SISTEMA.");
        }
        jdbc.sql("insert into usuario_preferencia (usuario_id, chave, valor, atualizado_em)"
                        + " values (:id, 'TEMA', :valor, :agora)"
                        + " on duplicate key update valor = :valor, atualizado_em = :agora")
                .param("id", usuarioId)
                .param("valor", tema.name())
                .param("agora", Timestamp.from(clock.instant()))
                .update();
        return tema;
    }

    private String trocarFoto(long usuarioId, String chave, String tipo) {
        String anterior = jdbc.sql("select foto_chave from usuario where id = :id for update")
                .param("id", usuarioId)
                .query((rs, linha) -> Optional.ofNullable(rs.getString("foto_chave")))
                .optional()
                .orElseThrow(FalhaAcesso::usuarioNaoEncontrado)
                .orElse(null);
        Instant agora = clock.instant();
        jdbc.sql("update usuario set foto_chave = :chave, foto_tipo = :tipo, foto_atualizada_em = :quando,"
                        + " atualizado_em = :agora where id = :id")
                .param("chave", chave)
                .param("tipo", tipo)
                .param("quando", chave == null ? null : Timestamp.from(agora))
                .param("agora", Timestamp.from(agora))
                .param("id", usuarioId)
                .update();
        return anterior;
    }

    private void remover(String chave) {
        if (chave == null) {
            return;
        }
        try {
            armazenamento.remover(chave);
        } catch (FalhaArmazenamento e) {
            // Objeto órfão no armazenamento; a referência no banco já está correta.
        }
    }

    private static long copiar(InputStream conteudo, Path destino) throws IOException {
        try (InputStream entrada = conteudo) {
            byte[] buffer = new byte[8192];
            long total = 0;
            try (var saida = Files.newOutputStream(destino)) {
                int lidos;
                while ((lidos = entrada.read(buffer)) != -1) {
                    total += lidos;
                    if (total > FOTO_MAXIMA) {
                        throw new FalhaAcesso(
                                HttpStatus.CONTENT_TOO_LARGE, "FOTO_GRANDE_DEMAIS", "A foto pode ter até 2 MB.");
                    }
                    saida.write(buffer, 0, lidos);
                }
            }
            return total;
        }
    }

    private static String tipo(Path arquivo) throws IOException {
        byte[] inicio = new byte[4];
        int lidos;
        try (InputStream entrada = Files.newInputStream(arquivo)) {
            lidos = entrada.readNBytes(inicio, 0, 4);
        }
        if (lidos >= 4 && Arrays.equals(Arrays.copyOf(inicio, 4), PNG)) {
            return "image/png";
        }
        if (lidos >= 3 && Arrays.equals(Arrays.copyOf(inicio, 3), JPG)) {
            return "image/jpeg";
        }
        return null;
    }

    private static FalhaAcesso campo(String campo, String mensagem) {
        return FalhaAcesso.requisicaoInvalida("DADOS_INVALIDOS", mensagem).comCampo(campo);
    }
}

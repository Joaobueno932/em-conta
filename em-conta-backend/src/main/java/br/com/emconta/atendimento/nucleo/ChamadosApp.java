package br.com.emconta.atendimento.nucleo;

import br.com.emconta.integracoes.ArmazenamentoObjetos;
import br.com.emconta.integracoes.ArmazenamentoObjetos.FalhaArmazenamento;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Chamados abertos pelo cliente no app/portal (canal APP; RN-APP-05). Cada associado tem um contato APP e uma
 * conversa; cada chamado é um ciclo de atendimento dessa conversa e entra na mesma fila, com as mesmas regras de
 * assumir, transferir, responder e encerrar. Não há triagem pelo menu nem janela de 24 horas, e as respostas da
 * equipe ficam ENTREGUES assim que registradas (o cliente as lê pela API do cliente).
 *
 * <p>Um chamado em andamento por associado (a conversa só tem um ciclo aberto): abrir outro enquanto há um
 * aberto é conflito {@code CHAMADO_EM_ANDAMENTO}; mensagens vão para o chamado aberto. Chamado encerrado é
 * somente leitura ({@code CHAMADO_ENCERRADO}).
 *
 * <p>Todas as leituras e escritas recebem o associado do acesso do cliente: um id de outro associado é
 * "não encontrado", igual a um id inexistente.
 */
@Service
public class ChamadosApp {

    public static final int TAMANHO_MAXIMO_TEXTO = Atendimentos.TAMANHO_MAXIMO_TEXTO;

    private final JdbcClient jdbc;
    private final ArmazenamentoObjetos armazenamento;
    private final AnexosProperties propriedades;
    private final AvisosAtendimento avisos;
    private final Clock clock;
    private final TransactionTemplate transacao;

    ChamadosApp(
            JdbcClient jdbc,
            ArmazenamentoObjetos armazenamento,
            AnexosProperties propriedades,
            AvisosAtendimento avisos,
            Clock clock,
            PlatformTransactionManager transacoes) {
        this.jdbc = jdbc;
        this.armazenamento = armazenamento;
        this.propriedades = propriedades;
        this.avisos = avisos;
        this.clock = clock;
        this.transacao = new TransactionTemplate(transacoes);
    }

    public record Chamado(
            long id,
            String situacao,
            Instant abertoEm,
            Instant encerradoEm,
            Instant ultimaMensagemEm,
            String resumo,
            Long abertoPorConta) {}

    public record Mensagem(
            long id,
            String direcao,
            String tipo,
            String texto,
            Instant criadaEm,
            Long autorContaId,
            Long autorUsuarioId,
            Anexo anexo) {}

    public record Anexo(long id, String categoria, String mime, String nome, Long tamanho) {}

    public record Arquivo(String nomeOriginal, String mimeDeclarado, InputStream conteudo) {}

    public record AnexoLeitura(String nome, String mime, long tamanho, String chave) {}

    // ------------------------------------------------------------------ escrita

    /** Abre um chamado com a primeira mensagem. @return id do chamado (ciclo de atendimento) */
    public long abrir(long conta, long associado, String nomeAssociado, String texto) {
        String conteudo = texto(texto);
        return exigir(transacao.execute(status -> {
            long conversa = conversa(associado, nomeAssociado);
            if (cicloAberto(conversa).isPresent()) {
                throw FalhaAtendimento.conflito(
                        "CHAMADO_EM_ANDAMENTO",
                        "Já existe um chamado em andamento. Envie a mensagem nele ou aguarde o encerramento.");
            }
            Instant agora = clock.instant();
            jdbc.sql(
                            "insert into atd_atendimento (conversa_id, situacao, iniciado_em) values (:c, 'AGUARDANDO', :agora)")
                    .param("c", conversa)
                    .param("agora", Timestamp.from(agora))
                    .update();
            long chamado = cicloAberto(conversa).orElseThrow();
            jdbc.sql("insert into atd_evento (conversa_id, atendimento_id, tipo, ocorrido_em)"
                            + " values (:c, :a, 'ATENDIMENTO_INICIADO', :agora)")
                    .param("c", conversa)
                    .param("a", chamado)
                    .param("agora", Timestamp.from(agora))
                    .update();
            registrarEntrada(conta, conversa, chamado, "TEXTO", conteudo, agora);
            return chamado;
        }));
    }

    /** Nova mensagem do cliente no chamado em andamento. @return id da mensagem */
    public long responder(long conta, long associado, long chamado, String texto) {
        String conteudo = texto(texto);
        return exigir(transacao.execute(status -> {
            long conversa = exigirAberto(associado, chamado);
            return registrarEntrada(conta, conversa, chamado, "TEXTO", conteudo, clock.instant());
        }));
    }

    /**
     * Anexo do cliente no chamado em andamento: mesmos formatos e limites dos anexos do atendimento, com
     * assinatura e tamanho conferidos antes de gravar. @return id da mensagem
     */
    public long anexar(long conta, long associado, long chamado, Arquivo arquivo, String legenda) {
        exigirAberto(associado, chamado); // antes de tudo: chamado de outro associado é "não encontrado"
        FormatosAnexo.Formato formato = FormatosAnexo.porMime(arquivo.mimeDeclarado())
                .orElseThrow(() -> FalhaAtendimento.campoInvalido(
                        "arquivo", "Tipo de arquivo não suportado. Envie " + FormatosAnexo.DESCRICAO_SUPORTADOS + "."));
        String nome = FormatosAnexo.nomeSeguro(arquivo.nomeOriginal());
        String extensao = FormatosAnexo.extensao(nome).orElse("");
        if (nome == null || !formato.extensoes().contains(extensao)) {
            throw FalhaAtendimento.campoInvalido(
                    "arquivo", "A extensão do arquivo não corresponde ao tipo " + formato.mime() + ".");
        }
        String legendaLimpa = legenda == null || legenda.isBlank() ? null : legenda.strip();
        if (legendaLimpa != null && legendaLimpa.length() > FormatosAnexo.TAMANHO_MAXIMO_LEGENDA) {
            throw FalhaAtendimento.campoInvalido(
                    "legenda", "Use no máximo " + FormatosAnexo.TAMANHO_MAXIMO_LEGENDA + " caracteres na legenda.");
        }
        if (!armazenamento.configurado()) {
            throw FalhaAtendimento.indisponivel(
                    "ARMAZENAMENTO_NAO_CONFIGURADO", "O armazenamento de anexos não está configurado.");
        }
        long limite = propriedades.limite(formato.categoria());
        Path temporario = null;
        try {
            temporario = Files.createTempFile("emconta-chamado-", ".tmp");
            copiarComLimite(arquivo.conteudo(), temporario, limite);
            ArquivoValidado validado;
            try {
                validado = ArquivoValidado.de(temporario, formato, limite);
                if (formato.categoria() == FormatosAnexo.Categoria.VIDEO) {
                    EstruturaVideo.exigirCodecsAceitos(temporario);
                }
            } catch (ArquivoValidado.Invalido e) {
                throw FalhaAtendimento.campoInvalido("arquivo", e.getMessage());
            }
            String chave = Midias.novaChave();
            try {
                armazenamento.gravar(chave, temporario, formato.mime());
            } catch (FalhaArmazenamento e) {
                throw FalhaAtendimento.indisponivel(
                        "ARMAZENAMENTO_INDISPONIVEL", "Não foi possível armazenar o arquivo. Tente de novo.");
            }
            try {
                return exigir(transacao.execute(status -> {
                    long conversa = exigirAberto(associado, chamado);
                    Instant agora = clock.instant();
                    long mensagem = registrarEntrada(
                            conta, conversa, chamado, formato.categoria().name(), legendaLimpa, agora);
                    jdbc.sql("insert into atd_anexo (mensagem_id, conversa_id, atendimento_id, direcao,"
                                    + " autor_conta_cliente_id, categoria, mime_type, nome, tamanho, sha256, chave_objeto,"
                                    + " situacao, criado_em, atualizado_em) values (:m, :c, :a, 'ENTRADA', :conta, :categoria,"
                                    + " :mime, :nome, :tamanho, :sha, :chave, 'DISPONIVEL', :agora, :agora)")
                            .param("m", mensagem)
                            .param("c", conversa)
                            .param("a", chamado)
                            .param("conta", conta)
                            .param("categoria", formato.categoria().name())
                            .param("mime", formato.mime())
                            .param("nome", nome)
                            .param("tamanho", validado.tamanho())
                            .param("sha", validado.sha256Hex())
                            .param("chave", chave)
                            .param("agora", Timestamp.from(agora))
                            .update();
                    return mensagem;
                }));
            } catch (RuntimeException e) {
                remover(chave);
                throw e;
            }
        } catch (IOException e) {
            throw FalhaAtendimento.indisponivel(
                    "ARQUIVO_NAO_RECEBIDO", "Não foi possível receber o arquivo. Tente de novo.");
        } finally {
            apagar(temporario);
        }
    }

    // ------------------------------------------------------------------ leitura

    public List<Chamado> listar(long associado) {
        return jdbc.sql(SELECT_CHAMADO + " where c.canal = 'APP' and c.associado_app_id = :associado"
                        + " order by a.iniciado_em desc, a.id desc limit 200")
                .param("associado", associado)
                .query(ChamadosApp::chamado)
                .list();
    }

    public Optional<Chamado> obter(long associado, long chamado) {
        return jdbc.sql(SELECT_CHAMADO + " where c.canal = 'APP' and c.associado_app_id = :associado and a.id = :id")
                .param("associado", associado)
                .param("id", chamado)
                .query(ChamadosApp::chamado)
                .optional();
    }

    /** Mensagens visíveis ao cliente: as dele e as respostas registradas pela equipe (nunca notas internas). */
    public List<Mensagem> mensagens(long associado, long chamado) {
        if (obter(associado, chamado).isEmpty()) {
            return List.of();
        }
        return jdbc.sql("select m.id, m.direcao, m.tipo, m.texto, m.criado_em, m.autor_conta_cliente_id,"
                        + " m.autor_usuario_id, x.id as anexo_id, x.categoria, x.mime_type, x.nome, x.tamanho"
                        + " from atd_mensagem m left join atd_anexo x on x.mensagem_id = m.id and x.situacao = 'DISPONIVEL'"
                        + " where m.atendimento_id = :a and (m.direcao = 'ENTRADA' or m.situacao = 'ENTREGUE')"
                        + " order by m.criado_em, m.id")
                .param("a", chamado)
                .query((rs, n) -> new Mensagem(
                        rs.getLong("id"),
                        rs.getString("direcao"),
                        rs.getString("tipo"),
                        rs.getString("texto"),
                        rs.getTimestamp("criado_em").toInstant(),
                        rs.getObject("autor_conta_cliente_id", Long.class),
                        rs.getObject("autor_usuario_id", Long.class),
                        rs.getObject("anexo_id") == null
                                ? null
                                : new Anexo(
                                        rs.getLong("anexo_id"),
                                        rs.getString("categoria"),
                                        rs.getString("mime_type"),
                                        rs.getString("nome"),
                                        rs.getObject("tamanho", Long.class))))
                .list();
    }

    /** Anexo disponível de um chamado do associado; qualquer outra combinação de ids é vazio. */
    public Optional<AnexoLeitura> anexo(long associado, long chamado, long anexo) {
        return jdbc.sql("select x.nome, x.mime_type, x.tamanho, x.chave_objeto from atd_anexo x"
                        + " join atd_atendimento a on a.id = x.atendimento_id"
                        + " join atd_conversa v on v.id = a.conversa_id join atd_contato c on c.id = v.contato_id"
                        + " where x.id = :x and a.id = :a and c.canal = 'APP' and c.associado_app_id = :associado"
                        + " and x.mensagem_id is not null and x.situacao = 'DISPONIVEL'"
                        + " and exists (select 1 from atd_mensagem m where m.id = x.mensagem_id"
                        + " and (m.direcao = 'ENTRADA' or m.situacao = 'ENTREGUE'))")
                .param("x", anexo)
                .param("a", chamado)
                .param("associado", associado)
                .query((rs, n) -> new AnexoLeitura(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getString(4)))
                .optional();
    }

    public Optional<ArmazenamentoObjetos.Objeto> abrir(AnexoLeitura anexo) {
        return armazenamento.abrir(anexo.chave(), null);
    }

    // ------------------------------------------------------------------ apoio

    private static final String SELECT_CHAMADO = "select a.id, a.situacao, a.iniciado_em, a.encerrado_em,"
            + " (select max(m.criado_em) from atd_mensagem m where m.atendimento_id = a.id) as ultima,"
            + " (select m.texto from atd_mensagem m where m.atendimento_id = a.id and m.direcao = 'ENTRADA'"
            + " order by m.id limit 1) as resumo,"
            + " (select m.autor_conta_cliente_id from atd_mensagem m where m.atendimento_id = a.id"
            + " and m.direcao = 'ENTRADA' order by m.id limit 1) as aberto_por"
            + " from atd_atendimento a join atd_conversa v on v.id = a.conversa_id"
            + " join atd_contato c on c.id = v.contato_id";

    private static Chamado chamado(ResultSet rs, int n) throws SQLException {
        String resumo = rs.getString("resumo");
        return new Chamado(
                rs.getLong("id"),
                rs.getString("situacao"),
                rs.getTimestamp("iniciado_em").toInstant(),
                rs.getTimestamp("encerrado_em") == null
                        ? null
                        : rs.getTimestamp("encerrado_em").toInstant(),
                rs.getTimestamp("ultima") == null
                        ? null
                        : rs.getTimestamp("ultima").toInstant(),
                resumo == null || resumo.length() <= 120 ? resumo : resumo.substring(0, 120),
                rs.getObject("aberto_por", Long.class));
    }

    /** Conversa APP do associado (criada na primeira vez), travada até o fim da transação. */
    private long conversa(long associado, String nomeAssociado) {
        Instant agora = clock.instant();
        jdbc.sql("insert ignore into atd_contato (canal, associado_app_id, nome_perfil, criado_em, atualizado_em)"
                        + " values ('APP', :associado, :nome, :agora, :agora)")
                .param("associado", associado)
                .param("nome", nomeAssociado)
                .param("agora", Timestamp.from(agora))
                .update();
        long contato = jdbc.sql("select id from atd_contato where associado_app_id = :associado")
                .param("associado", associado)
                .query(Long.class)
                .single();
        jdbc.sql(
                        "insert ignore into atd_conversa (contato_id, associado_id, criado_em) values (:contato, :associado, :agora)")
                .param("contato", contato)
                .param("associado", associado)
                .param("agora", Timestamp.from(agora))
                .update();
        return jdbc.sql("select id from atd_conversa where contato_id = :contato for update")
                .param("contato", contato)
                .query(Long.class)
                .single();
    }

    private Optional<Long> cicloAberto(long conversa) {
        return jdbc.sql("select id from atd_atendimento where conversa_id = :c and situacao <> 'ENCERRADO'")
                .param("c", conversa)
                .query(Long.class)
                .optional();
    }

    /** Conversa do chamado em andamento do associado; trava o chamado. */
    private long exigirAberto(long associado, long chamado) {
        Optional<Object[]> linha = jdbc.sql("select a.conversa_id, a.situacao from atd_atendimento a"
                        + " join atd_conversa v on v.id = a.conversa_id join atd_contato c on c.id = v.contato_id"
                        + " where a.id = :a and c.canal = 'APP' and c.associado_app_id = :associado for update of a")
                .param("a", chamado)
                .param("associado", associado)
                .query((rs, n) -> new Object[] {rs.getLong(1), rs.getString(2)})
                .optional();
        if (linha.isEmpty()) {
            throw FalhaAtendimento.naoEncontrado("CHAMADO_NAO_ENCONTRADO", "Chamado não encontrado.");
        }
        if ("ENCERRADO".equals(linha.get()[1])) {
            throw FalhaAtendimento.conflito(
                    "CHAMADO_ENCERRADO", "Este chamado foi encerrado. Abra um novo chamado para continuar.");
        }
        return (Long) linha.get()[0];
    }

    private long registrarEntrada(long conta, long conversa, long chamado, String tipo, String texto, Instant agora) {
        String correlacao = UUID.randomUUID().toString();
        jdbc.sql("insert into atd_mensagem (correlacao, conversa_id, atendimento_id, direcao, autor_conta_cliente_id,"
                        + " tipo, texto, situacao, criado_em, atualizado_em, origem) values (:correlacao, :c, :a, 'ENTRADA',"
                        + " :conta, :tipo, :texto, 'RECEBIDA', :agora, :agora, 'CONTATO')")
                .param("correlacao", correlacao)
                .param("c", conversa)
                .param("a", chamado)
                .param("conta", conta)
                .param("tipo", tipo)
                .param("texto", texto)
                .param("agora", Timestamp.from(agora))
                .update();
        jdbc.sql("update atd_conversa set ultima_entrada_em = :agora, ultima_mensagem_em = :agora where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("id", conversa)
                .update();
        avisos.conversa(conversa);
        return jdbc.sql("select id from atd_mensagem where correlacao = :correlacao")
                .param("correlacao", correlacao)
                .query(Long.class)
                .single();
    }

    private static String texto(String texto) {
        String conteudo = texto == null ? "" : texto.strip();
        if (conteudo.isEmpty() || conteudo.length() > TAMANHO_MAXIMO_TEXTO) {
            throw FalhaAtendimento.campoInvalido(
                    "texto", "Escreva uma mensagem de 1 a " + TAMANHO_MAXIMO_TEXTO + " caracteres.");
        }
        return conteudo;
    }

    private static long exigir(Long valor) {
        if (valor == null) {
            throw new IllegalStateException("transação sem resultado");
        }
        return valor;
    }

    private static void copiarComLimite(InputStream origem, Path destino, long limite) throws IOException {
        long total = 0;
        byte[] bloco = new byte[64 * 1024];
        try (InputStream entrada = origem;
                OutputStream saida = Files.newOutputStream(destino)) {
            int lidos;
            while ((lidos = entrada.read(bloco)) != -1) {
                total += lidos;
                if (total > limite) {
                    throw FalhaAtendimento.arquivoMuitoGrande(
                            "Arquivo acima do limite de " + FormatosAnexo.tamanhoLegivel(limite) + " para este tipo.");
                }
                saida.write(bloco, 0, lidos);
            }
        }
    }

    private void remover(String chave) {
        try {
            armazenamento.remover(chave);
        } catch (RuntimeException ignorada) {
            // objeto órfão sem registro: não é exposto a ninguém
        }
    }

    private static void apagar(Path temporario) {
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

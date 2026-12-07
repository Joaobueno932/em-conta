package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.faturamento.faturas.FalhaFaturas;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Webhook da Devex (AppTrigger). Payload e assinatura ainda não foram definidos pela Devex, então o evento não é
 * interpretado como verdade: o corpo bruto é guardado antes da resposta (idempotente pelo SHA-256), e o
 * processamento assíncrono só procura ids de título ou boleto conhecidos ({@code tituloId}, {@code boletoId},
 * {@code titulo.id}, {@code boleto.id}, {@code id}, em qualquer nível) e concilia essas cobranças consultando a
 * Solução 360. Sem id reconhecido, o evento fica IGNORADO; erro, FALHA (reprocessável).
 */
@Service
public class WebhookDevex {

    private static final Logger log = LoggerFactory.getLogger(WebhookDevex.class);
    private static final Set<String> CAMPOS_ID = Set.of("tituloId", "boletoId", "idTitulo", "idBoleto", "id");

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final RegistroCobrancas registro;
    private final ConciliacaoCobrancas conciliacao;
    private final Clock clock;
    private final TaskExecutor executor;

    WebhookDevex(
            JdbcClient jdbc,
            JsonMapper json,
            RegistroCobrancas registro,
            ConciliacaoCobrancas conciliacao,
            Clock clock,
            @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.executor = executor;
        this.jdbc = jdbc;
        this.json = json;
        this.registro = registro;
        this.conciliacao = conciliacao;
        this.clock = clock;
    }

    public record Recebido(long id, boolean repetido) {}

    /** Guarda o corpo bruto; o mesmo corpo de novo não duplica. */
    public Recebido receber(byte[] corpo) {
        String sha = sha256(corpo);
        try {
            jdbc.sql(
                            "insert into webhook_devex (sha256, corpo, situacao, recebido_em) values (:sha, :c, 'RECEBIDO', :agora)")
                    .param("sha", sha)
                    .param("c", corpo)
                    .param("agora", Timestamp.from(clock.instant()))
                    .update();
        } catch (DuplicateKeyException e) {
            long id = jdbc.sql("select id from webhook_devex where sha256 = :sha")
                    .param("sha", sha)
                    .query(Long.class)
                    .single();
            return new Recebido(id, true);
        }
        long id = jdbc.sql("select id from webhook_devex where sha256 = :sha")
                .param("sha", sha)
                .query(Long.class)
                .single();
        return new Recebido(id, false);
    }

    /** Processa depois da resposta, fora da thread da requisição. */
    public void processarAssincrono(long id) {
        executor.execute(() -> processar(id));
    }

    /** Processa (ou reprocessa) um evento guardado. Devolve a situação final. */
    public String processar(long id) {
        byte[] corpo = jdbc.sql("select corpo from webhook_devex where id = :id")
                .param("id", id)
                .query((rs, n) -> rs.getBytes(1))
                .optional()
                .orElseThrow(() -> FalhaFaturas.naoEncontrado("EVENTO_NAO_ENCONTRADO", "Evento não encontrado."));
        String situacao;
        String erro = null;
        try {
            Set<Long> cobrancas = new LinkedHashSet<>();
            for (String externo : ids(json.readTree(corpo))) {
                registro.porBoleto(externo).ifPresent(cobrancas::add);
                registro.porTitulo(externo).ifPresent(cobrancas::add);
            }
            if (cobrancas.isEmpty()) {
                situacao = "IGNORADO";
            } else {
                boolean todas = true;
                for (Long c : cobrancas) {
                    todas &= conciliacao.tentarConciliar(c);
                }
                situacao = todas ? "PROCESSADO" : "FALHA";
                if (!todas) {
                    erro = "Solução 360 indisponível na consulta; reprocessar";
                }
            }
        } catch (JacksonException e) {
            situacao = "FALHA";
            erro = "Corpo não é JSON";
        } catch (RuntimeException e) {
            situacao = "FALHA";
            erro = e.getClass().getSimpleName();
            log.warn("Webhook Devex {}: falha no processamento ({})", id, erro);
        }
        Instant agora = clock.instant();
        jdbc.sql(
                        "update webhook_devex set situacao = :s, erro = :e, tentativas = tentativas + 1, processado_em = :agora"
                                + " where id = :id")
                .param("s", situacao)
                .param("e", erro)
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .update();
        return situacao;
    }

    public record Evento(
            long id, String situacao, int tentativas, String erro, Instant recebidoEm, Instant processadoEm) {}

    public List<Evento> recentes(String situacao) {
        return jdbc.sql("select id, situacao, tentativas, erro, recebido_em, processado_em from webhook_devex"
                        + (situacao == null ? "" : " where situacao = :s")
                        + " order by recebido_em desc, id desc limit 200")
                .paramSource(situacao == null ? java.util.Map.of() : java.util.Map.of("s", situacao))
                .query((rs, n) -> new Evento(
                        rs.getLong(1),
                        rs.getString(2),
                        rs.getInt(3),
                        rs.getString(4),
                        rs.getTimestamp(5).toInstant(),
                        rs.getTimestamp(6) == null ? null : rs.getTimestamp(6).toInstant()))
                .list();
    }

    private static Set<String> ids(JsonNode no) {
        Set<String> ids = new LinkedHashSet<>();
        coletar(no, null, ids, 0);
        return ids;
    }

    private static void coletar(JsonNode no, String pai, Set<String> ids, int profundidade) {
        if (profundidade > 6 || ids.size() > 50) {
            return;
        }
        if (no.isObject()) {
            for (var campo : no.properties()) {
                JsonNode v = campo.getValue();
                boolean idDeTituloOuBoleto = CAMPOS_ID.contains(campo.getKey())
                        && (!"id".equals(campo.getKey())
                                || pai == null
                                || "titulo".equals(pai)
                                || "boleto".equals(pai)
                                || "data".equals(pai));
                if (idDeTituloOuBoleto && v.isValueNode() && !v.isNull()) {
                    ids.add(v.asString(""));
                } else {
                    coletar(v, campo.getKey(), ids, profundidade + 1);
                }
            }
        } else if (no.isArray()) {
            for (JsonNode item : no) {
                coletar(item, pai, ids, profundidade + 1);
            }
        }
    }

    static String sha256(byte[] corpo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(corpo));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

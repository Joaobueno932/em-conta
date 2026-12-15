package br.com.emconta.atendimento.nucleo;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demonstração local (8/8): uma conversa de WhatsApp sintética aguardando na fila do atendimento, ligada a um
 * associado da demonstração, com a primeira mensagem do contato. Nada é enviado (o WhatsApp não está configurado no
 * local). Só com o profile {@code local} e {@code emconta.demo.habilitado=true}; se a conversa já existe, fica como
 * está.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "emconta.demo.habilitado", havingValue = "true")
@Order(80)
class DemoAtendimentoLocal implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAtendimentoLocal.class);

    /** Número fictício (o DDD 67 com o prefixo 90000 não é atribuído). */
    private static final String WA_ID = "5567900009999";

    private final JdbcClient jdbc;
    private final Clock clock;

    DemoAtendimentoLocal(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean existe = jdbc.sql("select count(*) from atd_contato where wa_id = :w")
                        .param("w", WA_ID)
                        .query(Long.class)
                        .single()
                > 0;
        if (existe) {
            return;
        }
        Long associado = jdbc.sql("select id from associado where gdash_id = 'DEMO-C02'")
                .query(Long.class)
                .optional()
                .orElse(null);
        Timestamp agora = Timestamp.from(clock.instant());
        jdbc.sql("insert into atd_contato (canal, wa_id, nome_perfil, criado_em, atualizado_em)"
                        + " values ('WHATSAPP', :w, 'Bruno Demo Lima', :agora, :agora)")
                .param("w", WA_ID)
                .param("agora", agora)
                .update();
        long contato = jdbc.sql("select id from atd_contato where wa_id = :w")
                .param("w", WA_ID)
                .query(Long.class)
                .single();
        jdbc.sql("insert into atd_conversa (contato_id, associado_id, criado_em) values (:c, :a, :agora)")
                .param("c", contato)
                .param("a", associado)
                .param("agora", agora)
                .update();
        long conversa = jdbc.sql("select id from atd_conversa where contato_id = :c")
                .param("c", contato)
                .query(Long.class)
                .single();
        jdbc.sql("insert into atd_atendimento (conversa_id, situacao, iniciado_em) values (:c, 'AGUARDANDO', :agora)")
                .param("c", conversa)
                .param("agora", agora)
                .update();
        long atendimento = jdbc.sql("select id from atd_atendimento where conversa_id = :c")
                .param("c", conversa)
                .query(Long.class)
                .single();
        jdbc.sql("insert into atd_evento (conversa_id, atendimento_id, tipo, ocorrido_em)"
                        + " values (:c, :a, 'ATENDIMENTO_INICIADO', :agora)")
                .param("c", conversa)
                .param("a", atendimento)
                .param("agora", agora)
                .update();
        Instant agoraInstante = clock.instant();
        jdbc.sql("insert into atd_mensagem (correlacao, conversa_id, atendimento_id, direcao, tipo, texto, situacao,"
                        + " criado_em, atualizado_em, origem) values (:corr, :c, :a, 'ENTRADA', 'TEXTO', :texto,"
                        + " 'RECEBIDA', :agora, :agora, 'CONTATO')")
                .param("corr", UUID.randomUUID().toString())
                .param("c", conversa)
                .param("a", atendimento)
                .param(
                        "texto",
                        "Olá! Recebi a cobrança deste mês e queria entender o valor. (mensagem de demonstração)")
                .param("agora", Timestamp.from(agoraInstante))
                .update();
        jdbc.sql("update atd_conversa set ultima_entrada_em = :agora, ultima_mensagem_em = :agora where id = :id")
                .param("agora", Timestamp.from(agoraInstante))
                .param("id", conversa)
                .update();
        log.info("Demonstração local: conversa de atendimento sintética aguardando na fila");
    }
}

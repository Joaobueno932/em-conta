package br.com.emconta.faturamento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.configuracoes.CalendarioDiasUteis;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * Avisos no sino dos casos de inadimplência: promessa vencida, parcela do acordo vencida, atrasado na régua e prazo
 * da retirada de protesto/negativação. Um aviso por evento (a conferência seguinte não repete); vai ao responsável
 * ou, sem responsável, a quem tem inadimplencia:tratar. Dados sintéticos.
 */
class AvisosInadimplenciaIntegrationTests extends ApiIntegracao {

    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");

    @Autowired
    CalendarioDiasUteis calendario;

    private final LocalDate hoje = LocalDate.now(FUSO);

    @Test
    void promessaEParcelaVencidasAvisamQuemTrataUmaVezSo() throws InterruptedException {
        Navegador admin = administrador();
        String ven = emailUnico("ven");
        long vendas = criarAtivo(ven, Perfil.VENDAS).getId();

        // Promessa: registrada para amanhã e depois vencida, sem pagamento. Caso sem responsável.
        long comPromessa = associadoComUc(admin)[0];
        vencidaGdash(comPromessa, hoje.minusDays(5), "50.00");
        sincronizar(admin);
        long casoPromessa = caso(comPromessa);
        assertThat(admin.post(
                                "/api/v1/inadimplencia/casos/" + casoPromessa + "/contatos",
                                Map.of(
                                        "canal", "TELEFONE",
                                        "tipo", "COBRANCA_DIARIA",
                                        "resultado", "PROMESSA_PAGAMENTO",
                                        "promessaData", hoje.plusDays(1).toString()))
                        .getStatus())
                .isEqualTo(200);
        sincronizar(admin);
        assertThat(avisos(casoPromessa, "INADIMPLENCIA_PROMESSA_VENCIDA")).isZero();
        jdbc.sql("update inad_lembrete set data = :d where caso_id = :c")
                .param("d", hoje.minusDays(1))
                .param("c", casoPromessa)
                .update();
        sincronizar(admin);
        long recebidas = aguardar(casoPromessa, "INADIMPLENCIA_PROMESSA_VENCIDA");
        assertThat(recebidas).isPositive();
        assertThat(destinatarios(casoPromessa, "INADIMPLENCIA_PROMESSA_VENCIDA"))
                .doesNotContain(vendas);
        // Sem repetir na conferência seguinte.
        sincronizar(admin);
        Thread.sleep(500);
        assertThat(avisos(casoPromessa, "INADIMPLENCIA_PROMESSA_VENCIDA")).isEqualTo(recebidas);

        // Parcela do acordo vencida sem o "Pagou".
        long comAcordo = associadoComUc(admin)[0];
        vencidaGdash(comAcordo, hoje.minusDays(20), "90.00");
        sincronizar(admin);
        long casoAcordo = caso(comAcordo);
        JsonNode cartao =
                corpo(admin.get("/api/v1/inadimplencia/casos/" + casoAcordo)).get("cartao");
        assertThat(admin.post(
                                "/api/v1/inadimplencia/casos/" + casoAcordo + "/movimento",
                                Map.of(
                                        "versao", cartao.get("versao").asLong(),
                                        "destino", "EM_ACORDO",
                                        "acao", Map.of("data", hoje.toString()),
                                        "parcelas",
                                                List.of(Map.of(
                                                        "vencimento",
                                                        hoje.plusDays(10).toString(),
                                                        "valor",
                                                        90))))
                        .getStatus())
                .isEqualTo(200);
        jdbc.sql("update inad_lembrete set data = :d where caso_id = :c and tipo = 'PARCELA'")
                .param("d", hoje.minusDays(2))
                .param("c", casoAcordo)
                .update();
        sincronizar(admin);
        assertThat(aguardar(casoAcordo, "INADIMPLENCIA_PARCELA_VENCIDA")).isPositive();
        String detalhe = jdbc.sql("select detalhe from notificacao where referencia_id = :c and tipo = :t limit 1")
                .param("c", casoAcordo)
                .param("t", "INADIMPLENCIA_PARCELA_VENCIDA")
                .query(String.class)
                .single();
        assertThat(detalhe).contains("sem o registro \"Pagou\"");
    }

    @Test
    void atrasadoNaReguaAvisaSoOResponsavel() throws InterruptedException {
        Navegador admin = administrador();
        String fin = emailUnico("fin");
        long financeiro = criarAtivo(fin, Perfil.FINANCEIRO).getId();
        long associado = associadoComUc(admin)[0];
        long cobranca = vencidaGdash(associado, hoje.minusDays(10), "70.00");
        sincronizar(admin);
        long caso = caso(associado);
        JsonNode cartao =
                corpo(admin.get("/api/v1/inadimplencia/casos/" + caso)).get("cartao");
        assertThat(admin.post(
                                "/api/v1/inadimplencia/casos/" + caso + "/responsavel",
                                Map.of("versao", cartao.get("versao").asLong(), "responsavelId", financeiro))
                        .getStatus())
                .isEqualTo(200);

        // 10 dias: sem atraso. 50 dias: sugerida "Protestado" (de ação) e o caso continua em "Em cobrança".
        sincronizar(admin);
        assertThat(avisos(caso, "INADIMPLENCIA_ATRASADO_NA_REGUA")).isZero();
        jdbc.sql("update cobranca_gdash set vencimento = :v where id = :id")
                .param("v", hoje.minusDays(50))
                .param("id", cobranca)
                .update();
        sincronizar(admin);
        assertThat(aguardar(caso, "INADIMPLENCIA_ATRASADO_NA_REGUA")).isEqualTo(1);
        assertThat(destinatarios(caso, "INADIMPLENCIA_ATRASADO_NA_REGUA")).containsExactly(financeiro);
        sincronizar(admin);
        Thread.sleep(500);
        assertThat(avisos(caso, "INADIMPLENCIA_ATRASADO_NA_REGUA")).isEqualTo(1);
    }

    @Test
    void retiradaAvisaUmDiaUtilAntesENoVencimentoEnquantoAPendenciaEstaAberta() throws InterruptedException {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        jdbc.sql("update associado set negativacao = 'SCPC', negativado_em = :d where id = :id")
                .param("d", hoje.minusDays(30))
                .param("id", associado)
                .update();
        long cobranca = vencidaGdash(associado, hoje.minusDays(30), "40.00");
        sincronizar(admin);
        long caso = caso(associado);
        jdbc.sql("update cobranca_gdash set situacao = 'PAGA' where id = :id")
                .param("id", cobranca)
                .update();
        sincronizar(admin);
        Map<String, Object> retirada = jdbc.sql(
                        "select retirada_prazo, retirada_pendencia_id from inad_caso where id = :c")
                .param("c", caso)
                .query()
                .singleRow();
        assertThat(retirada.get("retirada_pendencia_id")).isNotNull();
        assertThat(avisos(caso, "INADIMPLENCIA_RETIRADA_PRAZO")).isZero();

        // A 1 dia útil do prazo.
        jdbc.sql("update inad_caso set retirada_prazo = :p where id = :c")
                .param("p", calendario.somarDiasUteis(hoje, 1))
                .param("c", caso)
                .update();
        sincronizar(admin);
        long antes = aguardar(caso, "INADIMPLENCIA_RETIRADA_PRAZO");
        assertThat(antes).isPositive();

        // Vencida: outro aviso; a conferência seguinte não repete.
        jdbc.sql("update inad_caso set retirada_prazo = :p where id = :c")
                .param("p", hoje.minusDays(1))
                .param("c", caso)
                .update();
        sincronizar(admin);
        long depois = aguardarMais(caso, "INADIMPLENCIA_RETIRADA_PRAZO", antes);
        sincronizar(admin);
        Thread.sleep(500);
        assertThat(avisos(caso, "INADIMPLENCIA_RETIRADA_PRAZO")).isEqualTo(depois);
        assertThat(jdbc.sql("select count(*) from inad_aviso where caso_id = :c")
                        .param("c", caso)
                        .query(Long.class)
                        .single())
                .isEqualTo(2);

        // Pendência resolvida: nada mais.
        jdbc.sql("update pendencia set situacao = 'RESOLVIDA', resolvida_em = now(6) where id = :p")
                .param("p", ((Number) retirada.get("retirada_pendencia_id")).longValue())
                .update();
        jdbc.sql("delete from inad_aviso where caso_id = :c").param("c", caso).update();
        sincronizar(admin);
        assertThat(jdbc.sql("select count(*) from inad_aviso where caso_id = :c")
                        .param("c", caso)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    // ------------------------------------------------------------------ apoio

    private long avisos(long caso, String tipo) {
        return jdbc.sql("select count(*) from notificacao where referencia_tipo = 'CASO_INADIMPLENCIA'"
                        + " and referencia_id = :c and tipo = :t")
                .param("c", caso)
                .param("t", tipo)
                .query(Long.class)
                .single();
    }

    private List<Long> destinatarios(long caso, String tipo) {
        return jdbc.sql("select usuario_id from notificacao where referencia_tipo = 'CASO_INADIMPLENCIA'"
                        + " and referencia_id = :c and tipo = :t")
                .param("c", caso)
                .param("t", tipo)
                .query(Long.class)
                .list();
    }

    private long aguardar(long caso, String tipo) throws InterruptedException {
        return aguardarMais(caso, tipo, 0);
    }

    /** Espera o ouvinte (depois do commit) registrar mais notificações que {@code atual}. */
    private long aguardarMais(long caso, String tipo, long atual) throws InterruptedException {
        Instant limite = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(limite)) {
            long n = avisos(caso, tipo);
            if (n > atual) {
                Thread.sleep(300);
                return avisos(caso, tipo);
            }
            Thread.sleep(100);
        }
        throw new AssertionError("O aviso " + tipo + " não chegou em 10 s.");
    }

    private void sincronizar(Navegador admin) {
        assertThat(admin.post("/api/v1/inadimplencia/sincronizacao", Map.of()).getStatus())
                .isEqualTo(200);
    }

    private long vencidaGdash(long associado, LocalDate vencimento, String valor) {
        String gdashId = "SINT-" + UUID.randomUUID().toString().substring(0, 12);
        jdbc.sql("insert into cobranca_gdash (gdash_id, gdash_cliente_id, associado_id, vencimento, situacao,"
                        + " valor_total, importada_em, atualizada_em) values (:g, 'CLI-SINT', :a, :v, 'VENCIDA',"
                        + " :valor, now(6), now(6))")
                .param("g", gdashId)
                .param("a", associado)
                .param("v", vencimento)
                .param("valor", new BigDecimal(valor))
                .update();
        return jdbc.sql("select id from cobranca_gdash where gdash_id = :g")
                .param("g", gdashId)
                .query(Long.class)
                .single();
    }

    private long caso(long associado) {
        return jdbc.sql("select max(id) from inad_caso where associado_id = :a")
                .param("a", associado)
                .query(Long.class)
                .single();
    }
}

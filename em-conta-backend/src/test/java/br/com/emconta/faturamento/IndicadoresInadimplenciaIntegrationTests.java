package br.com.emconta.faturamento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.faturamento.inadimplencia.FotoCarteira;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * Indicadores da inadimplência (etapa 6), isolados pela busca do associado sintético: carteira, regularizados,
 * promessas, acordos, ações, contatos, por responsável, taxa de recuperação e evolução mensal com a foto diária.
 */
class IndicadoresInadimplenciaIntegrationTests extends ApiIntegracao {

    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");

    @Autowired
    FotoCarteira foto;

    private final LocalDate hoje = LocalDate.now(FUSO);

    @Test
    void indicadoresDoPeriodoComFormulaFonteEFiltros() throws Exception {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        String nome = jdbc.sql("select nome from associado where id = :a")
                .param("a", associado)
                .query(String.class)
                .single();
        long antiga = vencidaGdash(associado, hoje.minusDays(50), "100.00");
        long recente = vencidaGdash(associado, hoje.minusDays(10), "40.00");
        sincronizar(admin);
        long caso = caso(associado);

        // Pagou a recente hoje: recebido de caso de inadimplência.
        jdbc.sql("update cobranca_gdash set situacao = 'PAGA', pagamento = :d, valor_pago = 40.00 where id = :id")
                .param("d", hoje)
                .param("id", recente)
                .update();
        // Promessa para amanhã (pendente) e acordo com duas parcelas; a primeira paga hoje.
        assertThat(admin.post(
                                "/api/v1/inadimplencia/casos/" + caso + "/contatos",
                                Map.of(
                                        "canal", "TELEFONE",
                                        "tipo", "COBRANCA_DIARIA",
                                        "resultado", "PROMESSA_PAGAMENTO",
                                        "promessaData", hoje.plusDays(1).toString()))
                        .getStatus())
                .isEqualTo(200);
        JsonNode cartao =
                corpo(admin.get("/api/v1/inadimplencia/casos/" + caso)).get("cartao");
        JsonNode acordo = corpo(admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/movimento",
                Map.of(
                        "versao", cartao.get("versao").asLong(),
                        "destino", "EM_ACORDO",
                        "acao", Map.of("data", hoje.toString()),
                        "parcelas",
                                List.of(
                                        Map.of("vencimento", hoje.plusDays(10).toString(), "valor", 50),
                                        Map.of("vencimento", hoje.plusDays(20).toString(), "valor", 50)))));
        long parcela = acordo.get("parcelas").get(0).get("id").asLong();
        assertThat(admin.post(
                                "/api/v1/inadimplencia/casos/" + caso + "/parcelas/" + parcela + "/pagamento",
                                Map.of("data", hoje.toString()))
                        .getStatus())
                .isEqualTo(200);

        String filtro = "de=" + hoje.minusDays(30) + "&ate=" + hoje.plusDays(30) + "&busca="
                + nome; // o Navegador monta a URL como template e codifica o espaço
        JsonNode r = corpo(admin.get("/api/v1/inadimplencia/indicadores?" + filtro));
        JsonNode i = r.get("indicadores");

        JsonNode carteira = i.get("carteira");
        assertThat(carteira.get("casos").asLong())
                .as(filtro + " → "
                        + corpo(admin.get("/api/v1/inadimplencia/casos/" + caso))
                                .get("cartao"))
                .isEqualTo(1);
        assertThat(carteira.get("total").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(valor(carteira.get("porFaixa"), "31 a 60 dias")
                        .get("quantidade")
                        .asLong())
                .isEqualTo(1);
        assertThat(valor(carteira.get("porColuna"), "Em acordo")
                        .get("quantidade")
                        .asLong())
                .isEqualTo(1);
        // RN-BI-02: período, fórmula, fonte, filtros e atualização em cada indicador.
        for (String k : List.of(
                "carteira",
                "regularizados",
                "promessas",
                "acordos",
                "acoes",
                "contatos",
                "responsaveis",
                "recuperacao",
                "evolucao")) {
            JsonNode meta = i.get(k).get("meta");
            assertThat(meta.get("formula").asString()).as(k).isNotBlank();
            assertThat(meta.get("fonte").asString()).as(k).isNotBlank();
            assertThat(meta.get("filtros").asString()).as(k).isNotBlank();
            assertThat(meta.get("atualizadoEm").asString()).as(k).isNotBlank();
            assertThat(meta.get("de").asString()).as(k).isNotBlank();
        }

        JsonNode promessas = i.get("promessas");
        assertThat(promessas.get("feitas").asLong()).isEqualTo(1);
        assertThat(promessas.get("pendentes").asLong()).isEqualTo(1);

        JsonNode acordos = i.get("acordos");
        assertThat(acordos.get("feitos").asLong()).isEqualTo(1);
        assertThat(acordos.get("valorAcordado").decimalValue()).isEqualByComparingTo("100");
        assertThat(acordos.get("parcelasPagasNoPrazo").asLong()).isEqualTo(1);
        assertThat(acordos.get("valorRecuperado").decimalValue()).isEqualByComparingTo("50");

        assertThat(valor(i.get("acoes").get("porAcao"), "ACORDO")
                        .get("quantidade")
                        .asLong())
                .isEqualTo(1);
        assertThat(valor(i.get("contatos").get("porCanal"), "TELEFONE")
                        .get("quantidade")
                        .asLong())
                .isEqualTo(1);
        assertThat(valor(i.get("contatos").get("porResultado"), "PROMESSA_PAGAMENTO")
                        .get("quantidade")
                        .asLong())
                .isEqualTo(1);

        JsonNode responsaveis = i.get("responsaveis").get("linhas");
        assertThat(responsaveis).hasSize(1);
        assertThat(responsaveis.get(0).has("responsavelId")
                        && !responsaveis.get(0).get("responsavelId").isNull())
                .isFalse();

        // Recebido de caso de inadimplência; sem foto no início do período, sem taxa (não inventa o passado).
        JsonNode recuperacao = i.get("recuperacao");
        assertThat(recuperacao.get("recebido").decimalValue()).isEqualByComparingTo("40.00");
        assertThat(recuperacao.has("taxa") && !recuperacao.get("taxa").isNull()).isFalse();
        assertThat(recuperacao.get("observacao").asString()).contains("Sem foto");

        // Foto de hoje: a taxa passa a existir para um período que começa hoje, e o mês atual tem dado.
        foto.fotografar();
        assertThat(foto.fotografarSeFaltar()).isFalse();
        JsonNode hojeEmDiante = corpo(admin.get("/api/v1/inadimplencia/indicadores?de=" + hoje + "&ate=" + hoje))
                .get("indicadores");
        assertThat(hojeEmDiante.at("/recuperacao/vencidoInicio").isNull()).isFalse();
        assertThat(hojeEmDiante.at("/evolucao/inicioSerie").asString()).isNotBlank();
        JsonNode meses = corpo(
                        admin.get("/api/v1/inadimplencia/indicadores?de=" + hoje.minusMonths(2) + "&ate=" + hoje))
                .at("/indicadores/evolucao/meses");
        JsonNode atual = meses.get(meses.size() - 1);
        assertThat(atual.get("mes").asString()).isEqualTo(YearMonth.from(hoje).toString());
        assertThat(atual.get("totalVencido").isNull()).isFalse();
        assertThat(atual.get("casosAbertos").asLong()).isPositive();
        // Meses antes da implantação da foto ficam sem dado.
        JsonNode antigo = meses.get(0);
        if (YearMonth.from(hoje.minusMonths(2)).isBefore(YearMonth.from(hoje))) {
            assertThat(antigo.has("totalVencido") && !antigo.get("totalVencido").isNull())
                    .isFalse();
        }
        long previstos = jdbc.sql("select count(*) from inad_foto_contatar where data = :d and caso_id = :c")
                .param("d", hoje)
                .param("c", caso)
                .query(Long.class)
                .single();
        // "Em acordo" não está nas colunas 1 a 6: não entra no "contatar hoje".
        assertThat(previstos).isZero();

        // Regularizado: paga a antiga e sincroniza.
        jdbc.sql("update cobranca_gdash set situacao = 'PAGA', pagamento = :d, valor_pago = 100.00 where id = :id")
                .param("d", hoje)
                .param("id", antiga)
                .update();
        sincronizar(admin);
        JsonNode depois =
                corpo(admin.get("/api/v1/inadimplencia/indicadores?" + filtro)).get("indicadores");
        assertThat(depois.at("/regularizados/casos").asLong()).isEqualTo(1);
        assertThat(depois.at("/regularizados/valor").decimalValue()).isEqualByComparingTo("140.00");
        assertThat(depois.at("/carteira/casos").asLong()).isZero();

        // CSV com fórmula e fonte; quem não tem a permissão não vê.
        MockHttpServletResponse csv = admin.get("/api/v1/inadimplencia/indicadores/exportacao?" + filtro);
        assertThat(csv.getStatus()).isEqualTo(200);
        String texto = csv.getContentAsString(StandardCharsets.UTF_8);
        assertThat(texto).startsWith("indicador;dimensao;medida;valor;de;ate;formula;fonte;filtros;atualizado_em");
        assertThat(texto).contains("Taxa de recuperação;;recebido;140.00");
        String ven = emailUnico("ven");
        criarAtivo(ven, Perfil.VENDAS);
        assertThat(logado(ven)
                        .get("/api/v1/inadimplencia/indicadores?" + filtro)
                        .getStatus())
                .isEqualTo(403);
        assertThat(admin.get("/api/v1/inadimplencia/indicadores?de=" + hoje + "&ate=" + hoje.minusDays(1))
                        .getStatus())
                .isEqualTo(400);
    }

    @Test
    void retiradaAbertaPelaPrescricaoTemPrazoDeCincoDiasUteis() {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        jdbc.sql("update associado set negativacao = 'SCPC', negativado_em = :d where id = :id")
                .param("d", hoje.minusDays(2000))
                .param("id", associado)
                .update();
        vencidaGdash(associado, hoje.minusDays(1900), "30.00");
        sincronizar(admin);
        long caso = caso(associado);
        JsonNode cartao =
                corpo(admin.get("/api/v1/inadimplencia/casos/" + caso)).get("cartao");
        assertThat(admin.post(
                                "/api/v1/inadimplencia/casos/" + caso + "/movimento",
                                Map.of(
                                        "versao",
                                        cartao.get("versao").asLong(),
                                        "destino",
                                        "PRESCRITO",
                                        "confirmarPrescricao",
                                        true))
                        .getStatus())
                .isEqualTo(200);
        Map<String, Object> r = jdbc.sql("select retirada_prazo, retirada_pendencia_id from inad_caso where id = :c")
                .param("c", caso)
                .query()
                .singleRow();
        assertThat(r.get("retirada_prazo")).isNotNull();
        assertThat(r.get("retirada_pendencia_id")).isNotNull();
    }

    // ------------------------------------------------------------------ apoio

    private static JsonNode valor(JsonNode lista, String rotulo) {
        for (JsonNode v : lista) {
            if (rotulo.equals(v.get("rotulo").asString())) {
                return v;
            }
        }
        throw new AssertionError("Sem " + rotulo + " em " + lista);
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

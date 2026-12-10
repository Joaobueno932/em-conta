package br.com.emconta.comercial;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.comercial.nucleo.Comissoes;
import br.com.emconta.faturamento.CobrancasHistoricasGdash;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * Comissões e metas (M13): uma comissão por associado (reprocessamento, concorrência), percentual vazio bloqueia a
 * apuração, cancelamento descarta a prevista, estorno antes e depois da aprovação, aprovação nunca da própria
 * comissão, mês fechado congela metas e comissões, exportação.
 */
class ComissoesIntegrationTests extends ApiIntegracao {

    /** Cada cenário usa um mês passado próprio: o fechamento é global. */
    private static final AtomicInteger MES =
            new AtomicInteger(ThreadLocalRandom.current().nextInt(0, 400));

    private static final AtomicInteger COMPETENCIA_COBRANCA = new AtomicInteger();

    @Autowired
    Comissoes comissoes;

    private Navegador admin;
    private long adminId;

    @BeforeEach
    void preparar() {
        percentual(10);
        String email = emailUnico("adm-comissao");
        adminId = criarAtivo(email, Perfil.ADMINISTRADOR).getId();
        admin = logado(email);
    }

    @AfterEach
    void restaurar() {
        percentual(null);
    }

    @Test
    void umaComissaoPorAssociadoMesmoComReprocessamentoConcorrente() throws Exception {
        long vendedor = criarAtivo(emailUnico("vend"), Perfil.ADMINISTRADOR).getId();
        Cenario c = cenario(vendedor);
        YearMonth mes = mesUnico();
        long cobranca = cobranca(c, "AGUARDANDO", "100.00");
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).containsExactly("PREVISTA");

        pagar(cobranca, "100.00", "1.00", "2.00", mes.atDay(10));
        List<Callable<Void>> tarefas =
                List.of(() -> sincronizar(c), () -> sincronizar(c), () -> sincronizar(c), () -> sincronizar(c));
        emParalelo(tarefas);
        comissoes.sincronizar(c.associado());

        Map<String, Object> linha = jdbc.sql("select situacao, base_valor, percentual, valor, competencia from comissao"
                        + " where associado_id = :a")
                .param("a", c.associado())
                .query()
                .singleRow();
        assertThat(linha.get("situacao")).isEqualTo("APURADA");
        assertThat((BigDecimal) linha.get("base_valor")).isEqualByComparingTo("100.00");
        assertThat(linha.get("percentual")).isEqualTo(10);
        assertThat((BigDecimal) linha.get("valor")).isEqualByComparingTo("10.00");
        assertThat(linha.get("competencia")).isEqualTo(mes.toString());

        // Uma segunda cobrança paga não cria outra comissão.
        long segunda = cobranca(c, "AGUARDANDO", "80.00");
        pagar(segunda, "80.00", "0", "0", mes.atDay(20));
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).containsExactly("APURADA");

        // Percentual alterado depois não recalcula.
        percentual(20);
        comissoes.sincronizar(c.associado());
        assertThat(jdbc.sql("select valor from comissao where associado_id = :a")
                        .param("a", c.associado())
                        .query(BigDecimal.class)
                        .single())
                .isEqualByComparingTo("10.00");
    }

    @Test
    void primeiraFaturaPagaNoGdashNuncaGeraComissao() {
        long vendedor = criarAtivo(emailUnico("vend"), Perfil.ADMINISTRADOR).getId();
        Cenario c = cenario(vendedor);
        YearMonth mes = mesUnico();
        historicaGdash(c, mes.atDay(2), CobrancasHistoricasGdash.Situacao.PAGA);
        long cobranca = cobranca(c, "AGUARDANDO", "100.00");
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).isEmpty();

        pagar(cobranca, "100.00", "0", "0", mes.atDay(15));
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).isEmpty();
    }

    @Test
    void historicaDoGdashPagaDepoisNaoTiraAComissao() {
        long vendedor = criarAtivo(emailUnico("vend"), Perfil.ADMINISTRADOR).getId();
        Cenario c = cenario(vendedor);
        YearMonth mes = mesUnico();
        long cobranca = cobranca(c, "AGUARDANDO", "100.00");
        pagar(cobranca, "100.00", "0", "0", mes.atDay(5));
        historicaGdash(c, mes.atDay(20), CobrancasHistoricasGdash.Situacao.PAGA);
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).containsExactly("APURADA");
    }

    @Test
    void historicaDoGdashNaoPagaNaoContaComoPrimeira() {
        long vendedor = criarAtivo(emailUnico("vend"), Perfil.ADMINISTRADOR).getId();
        Cenario c = cenario(vendedor);
        historicaGdash(c, null, CobrancasHistoricasGdash.Situacao.VENCIDA);
        long cobranca = cobranca(c, "AGUARDANDO", "100.00");
        pagar(cobranca, "100.00", "0", "0", mesUnico().atDay(5));
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).containsExactly("APURADA");
    }

    @Autowired
    CobrancasHistoricasGdash historicas;

    private void historicaGdash(Cenario c, LocalDate pagamento, CobrancasHistoricasGdash.Situacao situacao) {
        historicas.gravar(
                adminId,
                new CobrancasHistoricasGdash.Historica(
                        "SINT-" + ThreadLocalRandom.current().nextLong(1_000_000_000L),
                        "CLI-SINT",
                        c.associado(),
                        c.uc(),
                        YearMonth.of(2025, 10),
                        LocalDate.of(2025, 11, 10),
                        pagamento,
                        situacao,
                        situacao.name(),
                        null,
                        new BigDecimal("90.00"),
                        pagamento == null ? null : new BigDecimal("90.00"),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        "Empresa sintética",
                        null,
                        null,
                        null,
                        null));
    }

    @Test
    void percentualVazioBloqueiaAApuracao() {
        percentual(null);
        long vendedor = criarAtivo(emailUnico("vend"), Perfil.ADMINISTRADOR).getId();
        Cenario c = cenario(vendedor);
        long cobranca = cobranca(c, "AGUARDANDO", "100.00");
        pagar(cobranca, "100.00", "0", "0", mesUnico().atDay(5));
        comissoes.sincronizar(c.associado());
        JsonNode lista = corpo(admin.get("/api/v1/comissoes?vendedorId=" + vendedor));
        assertThat(lista.get("percentualVigente").isNull()).isTrue();
        assertThat(lista.at("/itens/0/situacao").asString()).isEqualTo("PREVISTA");
        assertThat(lista.at("/itens/0/motivo").asString()).contains("COMISSAO_PERCENTUAL");

        percentual(12);
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).containsExactly("APURADA");
    }

    @Test
    void semVendedorNaoGeraComissaoEAbrePendencia() {
        Cenario c = cenario(null);
        cobranca(c, "AGUARDANDO", "50.00");
        comissoes.sincronizar(c.associado());
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).isEmpty();
        assertThat(pendenciasSemVendedor(c.associado())).isEqualTo(1);

        long vendedor = criarAtivo(emailUnico("vend"), Perfil.ADMINISTRADOR).getId();
        vendedor(c.associado(), vendedor);
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).containsExactly("PREVISTA");
        assertThat(pendenciasSemVendedor(c.associado())).isZero();
    }

    @Test
    void cancelamentoDescartaAPrevistaSemEstorno() {
        long vendedor = criarAtivo(emailUnico("vend"), Perfil.ADMINISTRADOR).getId();
        Cenario c = cenario(vendedor);
        long cobranca = cobranca(c, "AGUARDANDO", "100.00");
        comissoes.sincronizar(c.associado());
        jdbc.sql("update cobranca set situacao = 'CANCELADA' where id = :id")
                .param("id", cobranca)
                .update();
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).containsExactly("DESCARTADA");
        assertThat(corpo(admin.get("/api/v1/comissoes?vendedorId=" + vendedor))
                        .get("itens")
                        .size())
                .isZero();

        // Nova cobrança emitida origina outra prevista: continua uma por associado.
        cobranca(c, "AGUARDANDO", "90.00");
        comissoes.sincronizar(c.associado());
        assertThat(situacoes(c.associado())).containsExactlyInAnyOrder("DESCARTADA", "PREVISTA");
    }

    @Test
    void aprovadorNaoAprovaAPropriaComissaoEMesFechadoCongela() throws Exception {
        // O administrador logado também é o vendedor.
        Cenario c = cenario(adminId);
        YearMonth mes = mesUnico();
        long cobranca = cobranca(c, "AGUARDANDO", "200.00");
        pagar(cobranca, "200.00", "0", "0", mes.atDay(3));
        comissoes.sincronizar(c.associado());
        assertThat(admin.post(
                                "/api/v1/metas",
                                Map.of(
                                        "alvo",
                                        "EQUIPE",
                                        "indicador",
                                        "RECEBIDO_PRIMEIRA_COBRANCA",
                                        "competencia",
                                        mes.toString(),
                                        "valorAlvo",
                                        1000))
                        .getStatus())
                .isEqualTo(201);

        JsonNode propria = corpo(admin.post("/api/v1/comissoes/aprovacao", Map.of("competencia", mes.toString())));
        assertThat(propria.get("aprovadas").asInt()).isZero();
        assertThat(propria.get("aguardandoOutroAprovador").asInt()).isEqualTo(1);
        assertThat(propria.get("mesFechado").asBoolean()).isFalse();
        assertThat(situacoes(c.associado())).containsExactly("APURADA");

        Navegador outro = administrador();
        JsonNode aprovacao = corpo(outro.post("/api/v1/comissoes/aprovacao", Map.of("competencia", mes.toString())));
        assertThat(aprovacao.get("aprovadas").asInt()).isEqualTo(1);
        assertThat(aprovacao.get("mesFechado").asBoolean()).isTrue();
        assertThat(situacoes(c.associado())).containsExactly("APROVADA");

        MockHttpServletResponse denovo =
                admin.post("/api/v1/comissoes/aprovacao", Map.of("competencia", mes.toString()));
        assertThat(denovo.getStatus()).isEqualTo(409);
        assertThat(codigo(denovo)).isEqualTo("MES_FECHADO");

        // Apuração congelada; metas do mês fechado não mudam.
        JsonNode apuracao = corpo(admin.get("/api/v1/metas/apuracao?competencia=" + mes));
        assertThat(apuracao.get("fechada").asBoolean()).isTrue();
        JsonNode meta = apuracao.at("/metas/0");
        assertThat(meta.get("realizado").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("200.00"));
        assertThat(codigo(admin.put(
                        "/api/v1/metas/" + meta.get("metaId").asLong(), Map.of("versao", 0, "valorAlvo", 2000))))
                .isEqualTo("MES_FECHADO");
        assertThat(admin.get("/api/v1/metas/apuracao/exportacao?competencia=" + mes)
                        .getContentAsString(StandardCharsets.UTF_8))
                .contains("FECHADO");
    }

    @Test
    void estornoAntesDaAprovacaoEAjusteNegativoDepois() throws Exception {
        long vendedor = criarAtivo(emailUnico("vend"), Perfil.ADMINISTRADOR).getId();

        // Antes da aprovação: pagamento-base desfeito → ESTORNADA automática.
        Cenario a = cenario(vendedor);
        long ca = cobranca(a, "AGUARDANDO", "100.00");
        pagar(ca, "100.00", "0", "0", mesUnico().atDay(8));
        comissoes.sincronizar(a.associado());
        jdbc.sql("update cobranca set situacao = 'AGUARDANDO' where id = :id")
                .param("id", ca)
                .update();
        comissoes.sincronizar(a.associado());
        assertThat(situacoes(a.associado())).containsExactly("ESTORNADA");
        comissoes.sincronizar(a.associado());
        assertThat(situacoes(a.associado())).containsExactly("ESTORNADA");

        // Depois da aprovação e do pagamento: o mês fechado não muda; nasce um ajuste negativo ligado.
        Cenario b = cenario(vendedor);
        YearMonth mes = mesUnico();
        long cb = cobranca(b, "AGUARDANDO", "300.00");
        pagar(cb, "300.00", "0", "0", mes.atDay(8));
        comissoes.sincronizar(b.associado());
        assertThat(corpo(admin.post("/api/v1/comissoes/aprovacao", Map.of("competencia", mes.toString())))
                        .get("mesFechado")
                        .asBoolean())
                .isTrue();
        long id = jdbc.sql("select id from comissao where associado_id = :a and tipo = 'NORMAL'")
                .param("a", b.associado())
                .query(Long.class)
                .single();
        JsonNode paga = corpo(admin.post(
                "/api/v1/comissoes/" + id + "/pagamento",
                Map.of("versao", versao(id), "data", LocalDate.now().toString(), "referencia", "Folha 12")));
        assertThat(paga.at("/comissao/situacao").asString()).isEqualTo("PAGA");

        MockHttpServletResponse estorno = admin.post(
                "/api/v1/comissoes/" + id + "/estorno",
                Map.of("versao", versao(id), "motivo", "Contrato rescindido no prazo de arrependimento"));
        assertThat(estorno.getStatus()).isEqualTo(200);
        Map<String, Object> ajuste = jdbc.sql(
                        "select situacao, valor, competencia from comissao" + " where comissao_origem_id = :o")
                .param("o", id)
                .query()
                .singleRow();
        assertThat(ajuste.get("situacao")).isEqualTo("APURADA");
        assertThat((BigDecimal) ajuste.get("valor")).isEqualByComparingTo("-30.00");
        assertThat((String) ajuste.get("competencia")).isNotEqualTo(mes.toString());
        assertThat(situacoes(b.associado())).contains("PAGA");

        // Segundo estorno e o pagamento-base desfeito depois não duplicam o ajuste.
        assertThat(codigo(admin.post(
                        "/api/v1/comissoes/" + id + "/estorno",
                        Map.of("versao", versao(id), "motivo", "Repetido por engano"))))
                .isEqualTo("JA_ESTORNADA");
        jdbc.sql("update cobranca set situacao = 'AGUARDANDO' where id = :id")
                .param("id", cb)
                .update();
        comissoes.sincronizar(b.associado());
        assertThat(jdbc.sql("select count(*) from comissao where comissao_origem_id = :o")
                        .param("o", id)
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);

        String csv = admin.get("/api/v1/comissoes/exportacao?vendedorId=" + vendedor)
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).contains("AJUSTE").contains("-30,00").contains("Folha 12");
    }

    @Test
    void semPermissaoNaoConsultaNemAprova() {
        Navegador comum = comPermissoes();
        assertThat(comum.get("/api/v1/comissoes").getStatus()).isEqualTo(403);
        assertThat(comum.get("/api/v1/metas?competencia=2026-01").getStatus()).isEqualTo(403);
        assertThat(comum.post("/api/v1/comissoes/aprovacao", Map.of("competencia", "2026-01"))
                        .getStatus())
                .isEqualTo(403);
    }

    // ------------------------------------------------------------------ apoio

    private record Cenario(long associado, long uc, long fatura) {}

    private Cenario cenario(Long vendedor) {
        long[] au = associadoComUc(admin);
        MockHttpServletResponse fatura = admin.post(
                "/api/v1/faturas",
                Map.of(
                        "ucId",
                        au[1],
                        "competencia",
                        YearMonth.now().minusMonths(1).toString(),
                        "valorConta",
                        191.93,
                        "energiaCompensadaKwh",
                        new BigDecimal("229"),
                        "tarifaKwh",
                        new BigDecimal("1.309830")));
        assertThat(fatura.getStatus()).isEqualTo(201);
        long faturaId = jdbc.sql("select id from fatura_concessionaria where uc_id = :uc and vigente")
                .param("uc", au[1])
                .query(Long.class)
                .single();
        if (vendedor != null) {
            vendedor(au[0], vendedor);
        }
        return new Cenario(au[0], au[1], faturaId);
    }

    private void vendedor(long associado, long usuario) {
        jdbc.sql("insert into associado_equipe (associado_id, papel, usuario_id) values (:a, 'VENDEDOR', :u)")
                .param("a", associado)
                .param("u", usuario)
                .update();
    }

    private long cobranca(Cenario c, String situacao, String valor) {
        String codigo = "CT-" + ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L);
        int n = COMPETENCIA_COBRANCA.incrementAndGet();
        jdbc.sql(
                        "insert into cobranca (codigo, associado_id, uc_id, fatura_id, competencia, situacao, modelo_comercial,"
                                + " energia_kwh, tarifa_kwh, tarifa_origem, desconto_percentual, valor, vencimento, criada_em,"
                                + " criada_por, atualizada_em) values (:codigo, :a, :uc, :f, :comp, :s, 'ASSOCIACAO', 100, 1,"
                                + " 'FATURA', 0, :valor, :venc, :agora, :u, :agora)")
                .param("codigo", codigo)
                .param("a", c.associado())
                .param("uc", c.uc())
                .param("f", c.fatura())
                .param("comp", YearMonth.of(1900, 1).plusMonths(n).toString())
                .param("s", situacao)
                .param("valor", new BigDecimal(valor))
                .param("venc", Date.valueOf(LocalDate.now()))
                .param("agora", Timestamp.from(Instant.now()))
                .param("u", adminId)
                .update();
        return jdbc.sql("select id from cobranca where codigo = :c")
                .param("c", codigo)
                .query(Long.class)
                .single();
    }

    private void pagar(long cobranca, String principal, String juros, String multa, LocalDate baixa) {
        BigDecimal pago = new BigDecimal(principal).add(new BigDecimal(juros)).add(new BigDecimal(multa));
        jdbc.sql("update cobranca set situacao = 'PAGA', valor_pago = :p, valor_juros_pago = :j, valor_multa_pago = :m,"
                        + " data_baixa = :d where id = :id")
                .param("p", pago)
                .param("j", new BigDecimal(juros))
                .param("m", new BigDecimal(multa))
                .param("d", Date.valueOf(baixa))
                .param("id", cobranca)
                .update();
    }

    private Void sincronizar(Cenario c) {
        comissoes.sincronizar(c.associado());
        return null;
    }

    private List<String> situacoes(long associado) {
        return jdbc.sql("select situacao from comissao where associado_id = :a and tipo = 'NORMAL' order by id")
                .param("a", associado)
                .query(String.class)
                .list();
    }

    private long versao(long comissao) {
        return jdbc.sql("select versao from comissao where id = :id")
                .param("id", comissao)
                .query(Long.class)
                .single();
    }

    private long pendenciasSemVendedor(long associado) {
        return jdbc.sql("select count(*) from pendencia where associado_id = :a and regra = 'SEM_VENDEDOR'"
                        + " and situacao = 'ABERTA'")
                .param("a", associado)
                .query(Long.class)
                .single();
    }

    private void percentual(Integer valor) {
        jdbc.sql("update parametro_sistema set valor = :v where chave = 'COMISSAO_PERCENTUAL'")
                .param("v", valor)
                .update();
    }

    private static YearMonth mesUnico() {
        return YearMonth.of(1980, 1).plusMonths(MES.incrementAndGet());
    }
}

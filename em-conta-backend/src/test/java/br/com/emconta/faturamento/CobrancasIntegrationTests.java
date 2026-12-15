package br.com.emconta.faturamento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.acesso.usuarios.Permissao;
import br.com.emconta.configuracoes.ConfiguracaoSimulador;
import br.com.emconta.configuracoes.ConfiguracoesSimulador;
import br.com.emconta.configuracoes.nucleo.SimuladorConfiguracoes;
import br.com.emconta.faturamento.cobrancas.ConsultaPeriodicaCobrancas;
import br.com.emconta.integracoes.PagamentosS360.SituacaoTitulo;
import br.com.emconta.integracoes.s360.Solucao360Falsa;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * Cobranças (M12) contra a Solução 360 falsa: emissão e conciliação, mapeamento das situações do título (acordo,
 * prescrição, bloqueio), emissão incerta sem título duplicado, pré-consulta de pagamento antes de cancelar ou mudar o
 * vencimento, impeditivos (modelo comercial, tarifa, DP-12), webhook idempotente, segunda via e permissões.
 */
class CobrancasIntegrationTests extends ApiIntegracao {

    private static final String BASE = "/api/v1/cobrancas";
    /** Tarifa lida da fatura: só referência na conferência. */
    private static final BigDecimal TARIFA = new BigDecimal("1.309830");
    /** Tarifa sem tributos de baixa tensão da planilha do simulador (configuração inicial). */
    private static final BigDecimal TARIFA_SIMULADOR = new BigDecimal("0.9866");

    private static final BigDecimal KWH = new BigDecimal("229");
    /** Cada cenário usa uma competência própria (a UC é nova; a competência só precisa ser válida). */
    private static final AtomicInteger MES = new AtomicInteger();

    @Autowired
    Solucao360Falsa s360;

    @Autowired
    ConsultaPeriodicaCobrancas consultaPeriodica;

    @Autowired
    ApplicationEventPublisher eventos;

    @Autowired
    ConfiguracoesSimulador simulador;

    @Autowired
    SimuladorConfiguracoes simuladorEdicao;

    private Navegador admin;

    @BeforeEach
    void parametros() {
        jdbc.sql("update parametro_sistema set valor = 15 where chave = 'COBRANCA_DESCONTO_PERCENTUAL'")
                .update();
        jdbc.sql("update parametro_sistema set valor = 10 where chave = 'COBRANCA_DIA_VENCIMENTO'")
                .update();
        s360.indisponivel(false);
        admin = administrador();
        garantirTarifasDaPlanilha();
    }

    /**
     * Outros testes gravam versões novas, às vezes com outra data de início. Em cada data de início usada, a versão
     * que vale volta às tarifas da planilha (no empate de data vale a de número maior), e assim em qualquer data.
     */
    private void garantirTarifasDaPlanilha() {
        ConfiguracaoSimulador padrao = ConfiguracaoSimulador.padrao();
        List<LocalDate> inicios = jdbc.sql("select distinct vigente_desde from configuracao_simulador")
                .query(LocalDate.class)
                .list();
        for (LocalDate inicio : inicios) {
            ConfiguracoesSimulador.Versao valendo = simulador.vigenteEm(inicio).orElseThrow();
            if (!valendo.configuracao().campos().equals(padrao.campos())) {
                simuladorEdicao.alterar(
                        autorQualquer(), ultimaVersao(), inicio, padrao, "Volta às tarifas da planilha (teste).");
            }
        }
    }

    private int ultimaVersao() {
        return jdbc.sql("select max(versao) from configuracao_simulador")
                .query(Integer.class)
                .single();
    }

    @Test
    void emiteRegistraEConciliaPagamentoComJurosEMultaDiscriminados() throws Exception {
        Cenario c = cenario("ASSOCIACAO", true, TARIFA);
        JsonNode contexto = corpo(admin.get(BASE + "/contexto?ucId=" + c.ucId() + "&competencia=" + c.competencia()));
        assertThat(contexto.get("aptidao").asString()).isEqualTo("APTA");
        // Fonte única: tarifa sem tributos da configuração do simulador (B1); a da fatura é só referência.
        BigDecimal esperado =
                KWH.multiply(TARIFA_SIMULADOR).multiply(new BigDecimal("0.85")).setScale(2, RoundingMode.HALF_UP);
        assertThat(contexto.get("valor").decimalValue()).isEqualByComparingTo(esperado);
        assertThat(contexto.get("tarifaOrigem").asString()).isEqualTo("SIMULADOR");
        assertThat(contexto.get("tarifaKwh").decimalValue()).isEqualByComparingTo(TARIFA_SIMULADOR);
        assertThat(contexto.get("classificacaoTarifaria").asString()).isEqualTo("B1");
        assertThat(contexto.get("tarifaFaturaKwh").decimalValue()).isEqualByComparingTo(TARIFA);
        assertThat(contexto.get("configuracaoSimuladorVersao").asInt())
                .isEqualTo(simulador.vigente().numero());
        assertThat(contexto.get("vencimento").asString())
                .isEqualTo(c.competencia().plusMonths(1).atDay(10).toString());

        MockHttpServletResponse emitida = admin.post(
                BASE, Map.of("ucId", c.ucId(), "competencia", c.competencia().toString()));
        assertThat(emitida.getStatus()).isEqualTo(201);
        JsonNode cobranca = corpo(emitida);
        long id = cobranca.at("/resumo/id").asLong();
        assertThat(cobranca.at("/resumo/codigo").asString()).startsWith("COB-");
        // Registro assíncrono concluído na primeira consulta: boleto e Pix visíveis.
        assertThat(cobranca.at("/resumo/situacao").asString()).isEqualTo("AGUARDANDO");
        assertThat(cobranca.get("linhaDigitavel").isNull()).isFalse();
        assertThat(cobranca.get("pixCopiaCola").isNull()).isFalse();
        assertThat(cobranca.at("/resumo/valor").decimalValue()).isEqualByComparingTo(esperado);
        assertThat(cobranca.get("tarifaOrigem").asString()).isEqualTo("SIMULADOR");
        assertThat(cobranca.get("classificacaoTarifaria").asString()).isEqualTo("B1");
        assertThat(cobranca.get("tarifaFaturaKwh").decimalValue()).isEqualByComparingTo(TARIFA);
        assertThat(tipos(cobranca))
                .contains("GERADA", "PAGADOR_VINCULADO", "TITULO_CRIADO", "BOLETO_SOLICITADO", "BOLETO_REGISTRADO");

        // Uma ativa por UC e competência.
        assertThat(codigo(admin.post(
                        BASE,
                        Map.of("ucId", c.ucId(), "competencia", c.competencia().toString()))))
                .isEqualTo("COBRANCA_JA_EMITIDA");

        s360.baixarTotal(cobranca.get("boletoIdExterno").asString(), new BigDecimal("1.50"), new BigDecimal("2.00"));
        consultaPeriodica.consultar();
        JsonNode paga = corpo(admin.get(BASE + "/" + id));
        assertThat(paga.at("/resumo/situacao").asString()).isEqualTo("PAGA");
        assertThat(paga.at("/pagamento/juros").decimalValue()).isEqualByComparingTo("1.50");
        assertThat(paga.at("/pagamento/multa").decimalValue()).isEqualByComparingTo("2.00");
        assertThat(paga.at("/pagamento/valorPago").decimalValue())
                .isEqualByComparingTo(esperado.add(new BigDecimal("3.50")));
        assertThat(admin.get(BASE + "/" + id + "/pdf").getStatus()).isEqualTo(200);
        assertThat(admin.get(BASE + "/exportacao?competencia=" + c.competencia())
                        .getContentAsString(StandardCharsets.UTF_8))
                .contains(paga.at("/resumo/codigo").asString());
    }

    /** Item 2: acordo → RENEGOCIADA; prescrição → CANCELADA; bloqueio → mantém a situação e abre pendência. */
    @Test
    void mapeiaAcordoPrescricaoEBloqueioDoTitulo() {
        JsonNode acordo = emitir(cenario("ASSOCIACAO", true, TARIFA));
        s360.situacaoDoTitulo(acordo.get("tituloIdExterno").asString(), SituacaoTitulo.BAIXADO_POR_ACORDO);
        JsonNode prescrita = emitir(cenario("ASSOCIACAO", true, TARIFA));
        s360.situacaoDoTitulo(prescrita.get("tituloIdExterno").asString(), SituacaoTitulo.BAIXADO_POR_PRESCRICAO);
        Cenario cb = cenario("ASSOCIACAO", true, TARIFA);
        JsonNode bloqueada = emitir(cb);
        s360.situacaoDoTitulo(bloqueada.get("tituloIdExterno").asString(), SituacaoTitulo.BLOQUEADO);

        consultaPeriodica.consultar();

        JsonNode r = detalhe(acordo);
        assertThat(r.at("/resumo/situacao").asString()).isEqualTo("RENEGOCIADA");
        assertThat(r.at("/resumo/recebido").isNull()).isTrue();
        assertThat(tipos(r)).contains("RENEGOCIADA");

        JsonNode p = detalhe(prescrita);
        assertThat(p.at("/resumo/situacao").asString()).isEqualTo("CANCELADA");
        assertThat(p.at("/resumo/observacao").asString()).isEqualTo("baixa por prescrição, sem recebimento");

        JsonNode b = detalhe(bloqueada);
        assertThat(b.at("/resumo/situacao").asString()).isEqualTo("AGUARDANDO");
        assertThat(b.at("/resumo/bloqueadaS360").asBoolean()).isTrue();
        assertThat(pendencias(cb.associadoId(), "REVISAO_COBRANCA")).isEqualTo(1);
        // Consultar de novo não duplica a pendência nem o evento.
        consultaPeriodica.consultar();
        assertThat(pendencias(cb.associadoId(), "REVISAO_COBRANCA")).isEqualTo(1);
        assertThat(tipos(detalhe(bloqueada)).stream().filter("BLOQUEADA_NA_S360"::equals))
                .hasSize(1);
    }

    /** Item 3: criação do título sem resposta não duplica o título; a nova tentativa adota o existente. */
    @Test
    void emissaoIncertaAdotaOTituloPeloCodigoNoHistorico() {
        Cenario c = cenario("ASSOCIACAO", true, TARIFA);
        s360.proximoTituloSemResposta();
        JsonNode incerta = corpo(admin.post(
                BASE, Map.of("ucId", c.ucId(), "competencia", c.competencia().toString())));
        long id = incerta.at("/resumo/id").asLong();
        assertThat(incerta.at("/resumo/situacao").asString()).isEqualTo("PROCESSANDO");
        assertThat(incerta.at("/resumo/emissaoIncerta").asBoolean()).isTrue();
        assertThat(incerta.get("tituloIdExterno").isNull()).isTrue();
        String pessoa = jdbc.sql("select pessoa_id from pessoa_s360 where associado_id = :a")
                .param("a", c.associadoId())
                .query(String.class)
                .single();
        assertThat(s360.titulosDaPessoa(pessoa)).hasSize(1);

        JsonNode retomada = corpo(admin.post(BASE + "/" + id + "/nova-tentativa", Map.of()));
        assertThat(retomada.at("/resumo/emissaoIncerta").asBoolean()).isFalse();
        assertThat(retomada.get("tituloIdExterno").asString())
                .isEqualTo(s360.titulosDaPessoa(pessoa).getFirst().id());
        assertThat(retomada.at("/resumo/situacao").asString()).isEqualTo("AGUARDANDO");
        assertThat(tipos(retomada))
                .contains("EMISSAO_INCERTA", "TITULO_RECUPERADO")
                .doesNotContain("TITULO_CRIADO");
        // Nenhum título a mais e um único boleto pedido.
        assertThat(s360.titulosDaPessoa(pessoa)).hasSize(1);
        assertThat(tipos(retomada).stream().filter("BOLETO_SOLICITADO"::equals)).hasSize(1);
    }

    /** Item 7: com pagamento total ou parcial no boleto, cancelar e mudar vencimento são recusados. */
    @Test
    void recusaCancelarOuMudarVencimentoComPagamentoNaS360() {
        JsonNode parcial = emitir(cenario("ASSOCIACAO", true, TARIFA));
        s360.baixarParcial(parcial.get("boletoIdExterno").asString(), new BigDecimal("50.00"));
        MockHttpServletResponse cancelamento = admin.post(
                BASE + "/" + id(parcial) + "/cancelamento",
                Map.of("versao", parcial.get("versao").asLong(), "motivo", "Emitida por engano"));
        assertThat(cancelamento.getStatus()).isEqualTo(409);
        assertThat(codigo(cancelamento)).isEqualTo("COBRANCA_COM_PAGAMENTO");
        JsonNode atualizada = detalhe(parcial);
        assertThat(atualizada.at("/resumo/situacao").asString()).isEqualTo("PARCIAL");
        assertThat(atualizada.at("/pagamento/valorPago").decimalValue()).isEqualByComparingTo("50.00");

        JsonNode paga = emitir(cenario("ASSOCIACAO", true, TARIFA));
        s360.baixarTotal(paga.get("boletoIdExterno").asString(), BigDecimal.ZERO, BigDecimal.ZERO);
        MockHttpServletResponse vencimento = admin.post(
                BASE + "/" + id(paga) + "/vencimento",
                Map.of(
                        "versao",
                        paga.get("versao").asLong(),
                        "vencimento",
                        LocalDate.now().plusDays(20).toString()));
        assertThat(codigo(vencimento)).isEqualTo("COBRANCA_COM_PAGAMENTO");
        assertThat(detalhe(paga).at("/resumo/situacao").asString()).isEqualTo("PAGA");

        // Sem pagamento: cancela na Solução 360 e libera a UC e competência.
        Cenario livre = cenario("ASSOCIACAO", true, TARIFA);
        JsonNode aberta = emitir(livre);
        JsonNode cancelada = corpo(admin.post(
                BASE + "/" + id(aberta) + "/cancelamento",
                Map.of("versao", aberta.get("versao").asLong(), "motivo", "Emitida por engano")));
        assertThat(cancelada.at("/resumo/situacao").asString()).isEqualTo("CANCELADA");
        assertThat(admin.post(
                                BASE,
                                Map.of(
                                        "ucId",
                                        livre.ucId(),
                                        "competencia",
                                        livre.competencia().toString()))
                        .getStatus())
                .isEqualTo(201);
    }

    @Test
    void bloqueiaModeloSemRegraTarifaAusenteEPagadorIncompleto() throws Exception {
        Cenario locacao = cenario("LOCACAO", true, TARIFA);
        MockHttpServletResponse r = admin.post(
                BASE,
                Map.of(
                        "ucId",
                        locacao.ucId(),
                        "competencia",
                        locacao.competencia().toString()));
        assertThat(r.getStatus()).isEqualTo(422);
        assertThat(corpo(r).get("motivos").toString())
                .contains("Regra de cálculo não definida para o modelo comercial");

        Cenario semModelo = cenario(null, true, TARIFA);
        assertThat(corpo(admin.get(BASE + "/contexto?ucId=" + semModelo.ucId() + "&competencia="
                                + semModelo.competencia()))
                        .get("motivos")
                        .toString())
                .contains("Modelo comercial não informado");

        // Fatura sem tarifa já não impede: a tarifa vem da configuração do simulador.
        Cenario semTarifa = cenario("ASSOCIACAO", true, null);
        String ctx = BASE + "/contexto?ucId=" + semTarifa.ucId() + "&competencia=" + semTarifa.competencia();
        JsonNode semTarifaNaFatura = corpo(admin.get(ctx));
        assertThat(semTarifaNaFatura.get("aptidao").asString()).isEqualTo("APTA");
        assertThat(semTarifaNaFatura.get("tarifaFaturaKwh").isNull()).isTrue();
        assertThat(emitir(semTarifa).get("tarifaOrigem").asString()).isEqualTo("SIMULADOR");

        // UC sem classificação tarifária: impeditiva.
        Cenario semClassificacao = cenario("ASSOCIACAO", true, TARIFA);
        jdbc.sql("update unidade_consumidora set classificacao_tarifaria = null where id = :id")
                .param("id", semClassificacao.ucId())
                .update();
        MockHttpServletResponse semClasse = admin.post(
                BASE,
                Map.of(
                        "ucId",
                        semClassificacao.ucId(),
                        "competencia",
                        semClassificacao.competencia().toString()));
        assertThat(semClasse.getStatus()).isEqualTo(422);
        assertThat(corpo(semClasse).get("motivos").toString()).contains("UC sem classificação tarifária");
        assertThat(admin.get(BASE + "/lotes/ucs?competencia=" + semClassificacao.competencia()
                                + "&semClassificacao=true")
                        .getContentAsString(StandardCharsets.UTF_8))
                .contains("\"ucId\":" + semClassificacao.ucId());

        // DP-12: sem endereço completo, bloqueia e abre pendência no associado.
        Cenario semEndereco = cenario("ASSOCIACAO", false, TARIFA);
        MockHttpServletResponse bloqueada = admin.post(
                BASE,
                Map.of(
                        "ucId",
                        semEndereco.ucId(),
                        "competencia",
                        semEndereco.competencia().toString()));
        assertThat(bloqueada.getStatus()).isEqualTo(422);
        assertThat(pendencias(semEndereco.associadoId(), "DADOS_PAGADOR")).isEqualTo(1);
    }

    @Autowired
    CobrancasHistoricasGdash historicas;

    /** Desconto do associado no M12, ativação na primeira cobrança, benemérito e cobrança já feita no GDASH. */
    @Test
    void usaODescontoDoAssociadoAtivaNaPrimeiraEBloqueiaBeneméritoEGdash() {
        Cenario c = cenario("ASSOCIACAO", true, TARIFA);
        assertThat(situacao(c.associadoId())).isEqualTo("CADASTRADO");
        jdbc.sql("update associado set desconto_percentual = 20.5 where id = :id")
                .param("id", c.associadoId())
                .update();
        JsonNode contexto = corpo(admin.get(BASE + "/contexto?ucId=" + c.ucId() + "&competencia=" + c.competencia()));
        BigDecimal esperado =
                KWH.multiply(TARIFA_SIMULADOR).multiply(new BigDecimal("0.795")).setScale(2, RoundingMode.HALF_UP);
        assertThat(contexto.get("valor").decimalValue()).isEqualByComparingTo(esperado);
        emitir(c);
        assertThat(situacao(c.associadoId())).isEqualTo("ATIVO");

        Cenario b = cenario("ASSOCIACAO", true, TARIFA);
        jdbc.sql("update associado set situacao = 'BENEMERITO' where id = :id")
                .param("id", b.associadoId())
                .update();
        MockHttpServletResponse benemerito = admin.post(
                BASE, Map.of("ucId", b.ucId(), "competencia", b.competencia().toString()));
        assertThat(benemerito.getStatus()).isEqualTo(422);
        assertThat(corpo(benemerito).get("motivos").toString()).contains("benemérito");

        Cenario g = cenario("ASSOCIACAO", true, TARIFA);
        historicas.gravar(
                usuarios.findAll().get(0).getId(),
                new CobrancasHistoricasGdash.Historica(
                        "SINT-" + UUID.randomUUID().toString().substring(0, 18),
                        "CLI-SINT",
                        g.associadoId(),
                        g.ucId(),
                        g.competencia(),
                        g.competencia().plusMonths(1).atDay(10),
                        null,
                        CobrancasHistoricasGdash.Situacao.AGUARDANDO_PAGAMENTO,
                        "Aguardando pagamento",
                        null,
                        new BigDecimal("100.00"),
                        null,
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
        MockHttpServletResponse gdash = admin.post(
                BASE, Map.of("ucId", g.ucId(), "competencia", g.competencia().toString()));
        assertThat(gdash.getStatus()).isEqualTo(422);
        assertThat(corpo(gdash).get("motivos").toString()).contains("GDASH");
    }

    /**
     * Relatório de revisão do administrador: cancelamento, mudança de vencimento e baixa manual do GDASH feitos por
     * quem tem o perfil Financeiro, filtrados por período e usuário, com CSV; o próprio Financeiro não vê o relatório.
     */
    @Test
    void relatorioDeRevisaoFinanceiraMostraCancelamentoVencimentoEBaixaGdashSoAoAdministrador() throws Exception {
        String email = emailUnico("financeiro");
        long autor = criarAtivo(email, Perfil.FINANCEIRO).getId();
        Navegador financeiro = logado(email);

        JsonNode cancelar = emitir(cenario("ASSOCIACAO", true, TARIFA));
        assertThat(financeiro
                        .post(
                                BASE + "/" + id(cancelar) + "/cancelamento",
                                Map.of("versao", cancelar.get("versao").asLong(), "motivo", "Duplicada no lote"))
                        .getStatus())
                .isEqualTo(200);
        JsonNode adiar = emitir(cenario("ASSOCIACAO", true, TARIFA));
        String novo = LocalDate.now().plusDays(15).toString();
        assertThat(financeiro
                        .post(
                                BASE + "/" + id(adiar) + "/vencimento",
                                Map.of("versao", adiar.get("versao").asLong(), "vencimento", novo))
                        .getStatus())
                .isEqualTo(200);

        Cenario g = cenario("ASSOCIACAO", true, TARIFA);
        String gdashId = "SINT-" + UUID.randomUUID().toString().substring(0, 18);
        historicas.gravar(autor, historicaEmAberto(gdashId, g));
        long gdash = jdbc.sql("select id from cobranca_gdash where gdash_id = :g")
                .param("g", gdashId)
                .query(Long.class)
                .single();
        assertThat(financeiro
                        .post(
                                "/api/v1/cobrancas-gdash/" + gdash + "/baixa-manual",
                                Map.of(
                                        "versao",
                                        0,
                                        "data",
                                        LocalDate.now().toString(),
                                        "valor",
                                        "100.00",
                                        "observacao",
                                        "Pix recebido na conta"))
                        .getStatus())
                .isEqualTo(200);

        String hoje = LocalDate.now().toString();
        String url = "/api/v1/auditoria/financeiro?de=" + hoje + "&ate=" + hoje + "&usuarioId=" + autor;
        JsonNode pagina = corpo(admin.get(url));
        assertThat(pagina.get("total").asLong()).isEqualTo(3);
        Map<String, JsonNode> porTipo = new HashMap<>();
        pagina.get("itens").forEach(i -> porTipo.put(i.get("tipo").asString(), i));
        assertThat(porTipo).containsOnlyKeys("CANCELAMENTO_COBRANCA", "VENCIMENTO_ALTERADO", "BAIXA_MANUAL_GDASH");
        assertThat(porTipo.get("CANCELAMENTO_COBRANCA").get("motivo").asString())
                .isEqualTo("Duplicada no lote");
        assertThat(porTipo.get("CANCELAMENTO_COBRANCA").at("/autor/id").asLong())
                .isEqualTo(autor);
        assertThat(porTipo.get("VENCIMENTO_ALTERADO").get("motivo").asString()).endsWith(novo);
        assertThat(porTipo.get("BAIXA_MANUAL_GDASH").get("referencia").asString())
                .isEqualTo(gdashId);
        assertThat(porTipo.get("BAIXA_MANUAL_GDASH").get("valor").decimalValue())
                .isEqualByComparingTo("100.00");

        JsonNode soBaixas = corpo(admin.get(url + "&tipo=BAIXA_MANUAL_GDASH"));
        assertThat(soBaixas.get("total").asLong()).isEqualTo(1);
        String ontem = LocalDate.now().minusDays(1).toString();
        assertThat(corpo(admin.get(
                                "/api/v1/auditoria/financeiro?de=" + ontem + "&ate=" + ontem + "&usuarioId=" + autor))
                        .get("total")
                        .asLong())
                .isZero();

        MockHttpServletResponse csv = admin.get(
                "/api/v1/auditoria/financeiro/exportacao?de=" + hoje + "&ate=" + hoje + "&usuarioId=" + autor);
        assertThat(csv.getStatus()).isEqualTo(200);
        String texto = csv.getContentAsString(StandardCharsets.UTF_8);
        assertThat(texto).startsWith("﻿tipo;data_hora;autor;associado;referencia;valor;motivo");
        assertThat(texto).contains("Duplicada no lote", "Pix recebido na conta", "100,00");

        assertThat(financeiro.get(url).getStatus()).isEqualTo(403);
        assertThat(admin.get("/api/v1/auditoria/financeiro?de=" + hoje + "&ate=" + ontem)
                        .getStatus())
                .isEqualTo(400);
    }

    private static CobrancasHistoricasGdash.Historica historicaEmAberto(String gdashId, Cenario g) {
        return new CobrancasHistoricasGdash.Historica(
                gdashId,
                "CLI-SINT",
                g.associadoId(),
                g.ucId(),
                g.competencia(),
                g.competencia().plusMonths(1).atDay(10),
                null,
                CobrancasHistoricasGdash.Situacao.AGUARDANDO_PAGAMENTO,
                "Aguardando pagamento",
                null,
                new BigDecimal("100.00"),
                null,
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
                null);
    }

    private String situacao(long associadoId) {
        return jdbc.sql("select situacao from associado where id = :id")
                .param("id", associadoId)
                .query(String.class)
                .single();
    }

    @Test
    void webhookGuardaOCorpoUmaVezEConciliaPeloBoleto() throws Exception {
        JsonNode cobranca = emitir(cenario("ASSOCIACAO", true, TARIFA));
        String boleto = cobranca.get("boletoIdExterno").asString();
        s360.baixarTotal(boleto, BigDecimal.ZERO, BigDecimal.ZERO);
        byte[] evento = ("{\"evento\":\"boleto.baixado\",\"boletoId\":\"" + boleto + "\",\"n\":\"" + UUID.randomUUID()
                        + "\"}")
                .getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < 2; i++) {
            int status = mvc.perform(MockMvcRequestBuilders.post("/api/v1/integracoes/devex/webhook")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(evento))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            assertThat(status).isEqualTo(200);
        }
        String sha = java.util.HexFormat.of()
                .formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(evento));
        assertThat(jdbc.sql("select count(*) from webhook_devex where sha256 = :s")
                        .param("s", sha)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        long eventoId = jdbc.sql("select id from webhook_devex where sha256 = :s")
                .param("s", sha)
                .query(Long.class)
                .single();
        Instant limite = Instant.now().plus(Duration.ofSeconds(10));
        while (!"PAGA".equals(detalhe(cobranca).at("/resumo/situacao").asString())
                && Instant.now().isBefore(limite)) {
            Thread.sleep(100);
        }
        assertThat(detalhe(cobranca).at("/resumo/situacao").asString()).isEqualTo("PAGA");
        JsonNode reprocessado =
                corpo(admin.post("/api/v1/integracoes/devex/eventos/" + eventoId + "/reprocessamento", Map.of()));
        assertThat(reprocessado.get("situacao").asString()).isEqualTo("PROCESSADO");

        // Sem id conhecido: guardado e ignorado.
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/integracoes/devex/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"evento\":\"outro\",\"x\":\"" + UUID.randomUUID() + "\"}"));
    }

    @Test
    void segundaViaMarcaANaoPagaEEnviaAPagaParaRevisao() {
        Cenario aberta = cenario("ASSOCIACAO", true, TARIFA);
        JsonNode naoPaga = emitir(aberta);
        Cenario quitada = cenario("ASSOCIACAO", true, TARIFA);
        JsonNode paga = emitir(quitada);
        s360.baixarTotal(paga.get("boletoIdExterno").asString(), BigDecimal.ZERO, BigDecimal.ZERO);
        consultaPeriodica.consultar();

        eventos.publishEvent(new FaturaSubstituida(naoPaga.get("faturaId").asLong(), 0, aberta.ucId(), "x"));
        eventos.publishEvent(new FaturaSubstituida(paga.get("faturaId").asLong(), 0, quitada.ucId(), "x"));

        assertThat(detalhe(naoPaga).at("/resumo/faturaSubstituida").asBoolean()).isTrue();
        assertThat(pendencias(aberta.associadoId(), "REVISAO_COBRANCA")).isZero();
        assertThat(detalhe(paga).at("/resumo/situacao").asString()).isEqualTo("PAGA");
        assertThat(pendencias(quitada.associadoId(), "REVISAO_COBRANCA")).isEqualTo(1);
    }

    @Test
    void permissoesDeCobrancas() {
        Navegador consulta = comPermissoes(Permissao.COBRANCAS_CONSULTAR);
        assertThat(consulta.get(BASE).getStatus()).isEqualTo(200);
        assertThat(consulta.get("/api/v1/links").getStatus()).isEqualTo(200);
        assertThat(consulta.post(BASE, Map.of("ucId", 1, "competencia", "2026-09"))
                        .getStatus())
                .isEqualTo(403);
        assertThat(consulta.get(BASE + "/contexto?ucId=1&competencia=2026-09").getStatus())
                .isEqualTo(403);
        Navegador emissor = comPermissoes(Permissao.COBRANCAS_EMITIR);
        assertThat(emissor.post(BASE + "/1/cancelamento", Map.of("versao", 0, "motivo", "x"))
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.FUNIL_CONSULTAR).get(BASE).getStatus())
                .isEqualTo(403);
    }

    /**
     * Fonte única da tarifa (15/12/2026): kWh compensado × tarifa sem tributos da configuração do simulador, pela
     * classificação da UC, × (1 − desconto). 109 kWh com 20% em B1: 109 × 0,9866 × 0,8 = R$ 86,03. B4 usa a sua tarifa;
     * uma versão nova da configuração vale para a próxima emissão, e a emitida guarda a versão que usou.
     */
    @Test
    void cobraPelaTarifaSemTributosDaConfiguracaoDoSimuladorPelaClassificacaoDaUc() {
        Cenario b1 = cenario("ASSOCIACAO", true, TARIFA, new BigDecimal("109"));
        jdbc.sql("update associado set desconto_percentual = 20 where id = :id")
                .param("id", b1.associadoId())
                .update();
        JsonNode emitida = emitir(b1);
        assertThat(emitida.at("/resumo/valor").decimalValue()).isEqualByComparingTo("86.03");
        assertThat(emitida.get("tarifaKwh").decimalValue()).isEqualByComparingTo("0.9866");
        int versaoUsada = emitida.get("configuracaoSimuladorVersao").asInt();
        assertThat(tipos(emitida)).contains("GERADA");

        Cenario b4 = cenario("ASSOCIACAO", true, TARIFA, new BigDecimal("109"));
        jdbc.sql("update unidade_consumidora set classificacao_tarifaria = 'B4' where id = :id")
                .param("id", b4.ucId())
                .update();
        jdbc.sql("update associado set desconto_percentual = 20 where id = :id")
                .param("id", b4.associadoId())
                .update();
        JsonNode emitidaB4 = emitir(b4);
        // 109 × 0,7204 × 0,8 = 62,81888 → 62,82
        assertThat(emitidaB4.at("/resumo/valor").decimalValue()).isEqualByComparingTo("62.82");
        assertThat(emitidaB4.get("classificacaoTarifaria").asString()).isEqualTo("B4");

        // Nova versão da configuração: a próxima emissão usa a tarifa nova; a anterior não muda.
        ConfiguracaoSimulador nova = comTarifaB1(1.0);
        try {
            ConfiguracoesSimulador.Versao gravada = simuladorEdicao.alterar(
                    autorQualquer(), ultimaVersao(), LocalDate.of(2026, 4, 8), nova, "Reajuste (teste).");
            Cenario depois = cenario("ASSOCIACAO", true, TARIFA, new BigDecimal("109"));
            jdbc.sql("update associado set desconto_percentual = 20 where id = :id")
                    .param("id", depois.associadoId())
                    .update();
            JsonNode reajustada = emitir(depois);
            assertThat(reajustada.at("/resumo/valor").decimalValue()).isEqualByComparingTo("87.20");
            assertThat(reajustada.get("configuracaoSimuladorVersao").asInt()).isEqualTo(gravada.numero());
            assertThat(detalhe(emitida).at("/resumo/valor").decimalValue()).isEqualByComparingTo("86.03");
            assertThat(detalhe(emitida).get("configuracaoSimuladorVersao").asInt())
                    .isEqualTo(versaoUsada);
        } finally {
            garantirTarifasDaPlanilha();
        }
    }

    /**
     * Vigência: a cobrança usa a versão vigente no último dia do mês da competência e grava qual usou; o simulador
     * (GET /configuracoes/simulador) usa a vigente hoje. Duas versões com datas de início diferentes.
     */
    @Test
    void usaAVersaoVigenteNaCompetenciaENaoAMaisRecente() {
        YearMonth antes = YearMonth.now().plusMonths(40);
        YearMonth depois = antes.plusMonths(6);
        LocalDate inicioA = antes.minusMonths(1).atDay(1);
        LocalDate inicioB = antes.plusMonths(3).atDay(15);
        try {
            ConfiguracoesSimulador.Versao a = simuladorEdicao.alterar(
                    autorQualquer(), ultimaVersao(), inicioA, comTarifaB1(0.9), "Tarifa A (teste).");
            ConfiguracoesSimulador.Versao b = simuladorEdicao.alterar(
                    autorQualquer(), ultimaVersao(), inicioB, comTarifaB1(1.2), "Tarifa B (teste).");

            // Competência antes do início de B: usa A, mesmo B sendo a mais recente. 100 × 0,9 × 0,8 = 72,00.
            JsonNode naA = emitir(cenarioCom(antes, new BigDecimal("100"), 20));
            assertThat(naA.at("/resumo/valor").decimalValue()).isEqualByComparingTo("72.00");
            assertThat(naA.get("configuracaoSimuladorVersao").asInt()).isEqualTo(a.numero());
            // Competência depois do início de B: 100 × 1,2 × 0,8 = 96,00.
            JsonNode naB = emitir(cenarioCom(depois, new BigDecimal("100"), 20));
            assertThat(naB.at("/resumo/valor").decimalValue()).isEqualByComparingTo("96.00");
            assertThat(naB.get("configuracaoSimuladorVersao").asInt()).isEqualTo(b.numero());
            // O mês em que B começa (dia 15) já usa B: vale a vigente no último dia da competência.
            assertThat(simulador
                            .vigenteNaCompetencia(YearMonth.from(inicioB))
                            .orElseThrow()
                            .numero())
                    .isEqualTo(b.numero());

            // O simulador usa a vigente hoje: nenhuma das duas, que começam no futuro.
            assertThat(corpo(admin.get("/api/v1/configuracoes/simulador"))
                            .at("/configuracao/tarifas/baixaTensao/semImposto")
                            .asDouble())
                    .isEqualTo(0.9866);
            // Antes do início da primeira versão não há configuração: a emissão fica impedida.
            assertThat(simulador.vigenteEm(LocalDate.of(2026, 4, 7))).isEmpty();
        } finally {
            garantirTarifasDaPlanilha();
        }
    }

    /**
     * Três cobranças do GDASH que seguem a regra (só os números, sem dados do cliente): kWh compensado, desconto e o
     * total cobrado no GDASH. O valor Em Conta fica a até R$ 0,05 do total do GDASH.
     */
    @Test
    void bateComCobrancasDoGdashEmAteCincoCentavos() {
        record Caso(String kwh, int desconto, String esperado, String gdash) {}
        List<Caso> casos = List.of(
                new Caso("194", 20, "153.12", "153.12"),
                new Caso("460", 25, "340.38", "340.37"),
                new Caso("135", 23, "102.56", "102.55"));
        for (Caso caso : casos) {
            Cenario c = cenario("ASSOCIACAO", true, TARIFA, new BigDecimal(caso.kwh()));
            jdbc.sql("update associado set desconto_percentual = :d where id = :id")
                    .param("d", caso.desconto())
                    .param("id", c.associadoId())
                    .update();
            BigDecimal valor = emitir(c).at("/resumo/valor").decimalValue();
            assertThat(valor).isEqualByComparingTo(caso.esperado());
            assertThat(valor.subtract(new BigDecimal(caso.gdash())).abs()).isLessThanOrEqualTo(new BigDecimal("0.05"));
        }
    }

    /** Cobranças emitidas antes da fonte única: só o relatório da diferença, nada muda. */
    @Test
    void relatorioDaDiferencaDeTarifaNaoAlteraAsCobrancasAntigas() throws Exception {
        JsonNode antiga = emitir(cenario("ASSOCIACAO", true, TARIFA));
        // Simula a cobrança emitida antes: tarifa da fatura (229 × 1,30983 × 0,85 = 254,98).
        jdbc.sql("update cobranca set tarifa_origem = 'FATURA', tarifa_kwh = 1.30983, valor = 254.98,"
                        + " classificacao_tarifaria = null, configuracao_simulador_versao = null,"
                        + " tarifa_fatura_kwh = null where id = :id")
                .param("id", id(antiga))
                .update();
        String csv = admin.get(BASE + "/diferencas-tarifa/exportacao").getContentAsString(StandardCharsets.UTF_8);
        String codigo = antiga.at("/resumo/codigo").asString();
        String linha = csv.lines().filter(l -> l.startsWith(codigo)).findFirst().orElseThrow();
        // 229 × 0,9866 × 0,85 = 192,04; diferença −62,94.
        assertThat(linha).contains(";FATURA;B1;0,9866;").endsWith(";254,98;192,04;-62,94");
        assertThat(detalhe(antiga).at("/resumo/valor").decimalValue()).isEqualByComparingTo("254.98");
        assertThat(comPermissoes(Permissao.FUNIL_CONSULTAR)
                        .get(BASE + "/diferencas-tarifa/exportacao")
                        .getStatus())
                .isEqualTo(403);
    }

    // ------------------------------------------------------------------ apoio

    private long autorQualquer() {
        return jdbc.sql("select min(id) from usuario").query(Long.class).single();
    }

    private record Cenario(long associadoId, long ucId, YearMonth competencia) {}

    /** A configuração da planilha com outra tarifa de baixa tensão (B1). */
    private static ConfiguracaoSimulador comTarifaB1(double tarifa) {
        ConfiguracaoSimulador p = ConfiguracaoSimulador.padrao();
        return new ConfiguracaoSimulador(
                p.vigenciaTarifas(),
                p.impostos(),
                new ConfiguracaoSimulador.Tarifas(
                        new ConfiguracaoSimulador.Tarifa(
                                tarifa, p.tarifas().baixaTensao().pisCofins()),
                        p.tarifas().baixaTensaoB4(),
                        p.tarifas().foraPonta(),
                        p.tarifas().ponta(),
                        p.tarifas().demanda()),
                p.bandeiras(),
                p.cosipResidencial(),
                p.cosipDemais(),
                p.consumoMinimo(),
                p.usina(),
                p.projecao(),
                p.descontoPadrao(),
                p.validadePropostaDias(),
                p.institucional(),
                p.observacoesProposta());
    }

    /** Cenário B1 com competência, kWh e desconto escolhidos. */
    private Cenario cenarioCom(YearMonth competencia, BigDecimal kwh, int desconto) {
        Cenario c = cenario("ASSOCIACAO", true, TARIFA, kwh, competencia);
        jdbc.sql("update associado set desconto_percentual = :d where id = :id")
                .param("d", desconto)
                .param("id", c.associadoId())
                .update();
        return c;
    }

    /** Associado PJ com UC e fatura conferida (229 kWh compensados) numa competência futura própria. */
    private Cenario cenario(String modelo, boolean enderecoCompleto, BigDecimal tarifa) {
        return cenario(modelo, enderecoCompleto, tarifa, KWH);
    }

    private Cenario cenario(String modelo, boolean enderecoCompleto, BigDecimal tarifa, BigDecimal kwh) {
        return cenario(
                modelo, enderecoCompleto, tarifa, kwh, YearMonth.now().plusMonths(1 + MES.getAndIncrement() % 12));
    }

    private Cenario cenario(
            String modelo, boolean enderecoCompleto, BigDecimal tarifa, BigDecimal kwh, YearMonth competencia) {
        long[] au = associadoComUc(admin);
        jdbc.sql("update associado set endereco_cep = '79000000', endereco_logradouro = 'Rua A',"
                        + " endereco_numero = :n, endereco_bairro = 'Centro', endereco_cidade = 'Campo Grande',"
                        + " endereco_uf = 'MS' where id = :id")
                .param("n", enderecoCompleto ? "10" : null)
                .param("id", au[0])
                .update();
        if (modelo != null) {
            long versao = corpo(admin.get("/api/v1/associados/" + au[0]))
                    .get("versao")
                    .asLong();
            MockHttpServletResponse r = admin.put(
                    "/api/v1/associados/" + au[0] + "/modelo-comercial", Map.of("versao", versao, "modelo", modelo));
            assertThat(r.getStatus()).isEqualTo(200);
        }
        Map<String, Object> fatura = new HashMap<>();
        fatura.put("ucId", au[1]);
        fatura.put("competencia", competencia.toString());
        fatura.put("valorConta", 191.93);
        fatura.put("energiaCompensadaKwh", kwh);
        if (tarifa != null) {
            fatura.put("tarifaKwh", tarifa);
        }
        assertThat(admin.post("/api/v1/faturas", fatura).getStatus()).isEqualTo(201);
        return new Cenario(au[0], au[1], competencia);
    }

    private JsonNode emitir(Cenario c) {
        MockHttpServletResponse r = admin.post(
                BASE, Map.of("ucId", c.ucId(), "competencia", c.competencia().toString()));
        assertThat(r.getStatus()).isEqualTo(201);
        JsonNode cobranca = corpo(r);
        assertThat(cobranca.at("/resumo/situacao").asString()).isEqualTo("AGUARDANDO");
        return cobranca;
    }

    private JsonNode detalhe(JsonNode cobranca) {
        return corpo(admin.get(BASE + "/" + id(cobranca)));
    }

    private static long id(JsonNode cobranca) {
        return cobranca.at("/resumo/id").asLong();
    }

    private static List<String> tipos(JsonNode cobranca) {
        return java.util.stream.StreamSupport.stream(cobranca.get("eventos").spliterator(), false)
                .map(e -> e.get("tipo").asString())
                .toList();
    }

    private long pendencias(long associadoId, String regra) {
        return jdbc.sql("select count(*) from pendencia where associado_id = :a and regra = :r and situacao = 'ABERTA'")
                .param("a", associadoId)
                .param("r", regra)
                .query(Long.class)
                .single();
    }
}

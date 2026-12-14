package br.com.emconta.faturamento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.acesso.usuarios.Permissao;
import br.com.emconta.configuracoes.CalendarioDiasUteis;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * Acompanhamento de inadimplência (etapa 2: o caso e a régua), sobre MySQL real com cobranças históricas sintéticas
 * do GDASH: entrada e saída automáticas, coluna sugerida, movimentos, acordo, prescrição, cobrança diária e
 * permissões.
 */
class InadimplenciaIntegrationTests extends ApiIntegracao {

    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");

    @Autowired
    CalendarioDiasUteis calendario;

    private final LocalDate hoje = LocalDate.now(FUSO);

    // ------------------------------------------------------------------ entrada, régua e saída

    @Test
    void entraPelaReguaOuPelaMarcaAtualizaODESaiRegularizadoComPendenciaDeRetirada() {
        Navegador admin = administrador();
        long semMarca = associadoComUc(admin)[0];
        long vencida = vencidaGdash(semMarca, hoje.minusDays(10), "150.00");
        long negativado = associadoComUc(admin)[0];
        jdbc.sql("update associado set negativacao = 'SCPC', negativado_em = :d where id = :id")
                .param("d", hoje.minusDays(5))
                .param("id", negativado)
                .update();
        long vencidaNegativado = vencidaGdash(negativado, hoje.minusDays(3), "80.00");

        sincronizar(admin);
        JsonNode cartao = cartao(admin, semMarca);
        assertThat(cartao.get("coluna").asString()).isEqualTo("EM_COBRANCA");
        assertThat(cartao.get("dias").asLong()).isEqualTo(10);
        assertThat(cartao.get("totalVencido").decimalValue()).isEqualByComparingTo("150.00");
        assertThat(cartao.get("totalGdash").decimalValue()).isEqualByComparingTo("150.00");
        assertThat(cartao.get("quantidadeCobrancas").asInt()).isEqualTo(1);
        assertThat(cartao.get("atrasadoNaRegua").asBoolean()).isFalse();
        // Marca SCPC do GDASH: entra em "Negativado", mesmo com poucos dias.
        assertThat(cartao(admin, negativado).get("coluna").asString()).isEqualTo("NEGATIVADO");

        // Uma cobrança mais antiga aparece: o D muda, o caso não se move e fica "atrasado na régua".
        vencidaGdash(semMarca, hoje.minusDays(42), "50.00");
        sincronizar(admin);
        cartao = cartao(admin, semMarca);
        assertThat(cartao.get("coluna").asString()).isEqualTo("EM_COBRANCA");
        assertThat(cartao.get("dias").asLong()).isEqualTo(42);
        assertThat(cartao.get("colunaSugerida").asString()).isEqualTo("AVISO_PROTESTO");
        assertThat(cartao.get("atrasadoNaRegua").asBoolean()).isTrue();
        assertThat(cartao.get("quantidadeCobrancas").asInt()).isEqualTo(2);
        JsonNode atrasados = corpo(admin.get("/api/v1/inadimplencia/quadro?atrasadosNaRegua=true"));
        assertThat(ids(atrasados)).contains(semMarca).doesNotContain(negativado);

        // Tudo pago: sai como "Regularizado"; o negativado ganha a pendência de retirar em 5 dias úteis.
        long casoNegativado = caso(negativado);
        pagar(vencida);
        jdbc.sql("update cobranca_gdash set situacao = 'PAGA' where associado_id = :a")
                .param("a", semMarca)
                .update();
        pagar(vencidaNegativado);
        sincronizar(admin);
        assertThat(ids(corpo(admin.get("/api/v1/inadimplencia/quadro")))).doesNotContain(semMarca, negativado);
        JsonNode detalhe = corpo(admin.get("/api/v1/inadimplencia/casos/" + casoNegativado));
        assertThat(detalhe.at("/cartao/situacao").asString()).isEqualTo("REGULARIZADO");
        assertThat(tipos(detalhe)).containsExactly("ENTRADA", "REGULARIZADO");
        String prazo = String.format("%1$td/%1$tm/%1$tY", calendario.somarDiasUteis(hoje, 5));
        assertThat(pendencias(negativado, "RETIRAR_PROTESTO_NEGATIVACAO"))
                .singleElement()
                .satisfies(d -> assertThat(d).contains("até " + prazo));
        assertThat(pendencias(semMarca, "RETIRAR_PROTESTO_NEGATIVACAO")).isEmpty();

        // Nova cobrança vencida depois de regularizado: um caso novo.
        vencidaGdash(semMarca, hoje.minusDays(2), "30.00");
        sincronizar(admin);
        assertThat(cartao(admin, semMarca).get("id").asLong()).isNotEqualTo(caso(semMarca, "REGULARIZADO"));

        // A retirada registrada no caso regularizado tira a marca e fecha a pendência.
        MockHttpServletResponse retirada = admin.post(
                "/api/v1/inadimplencia/casos/" + casoNegativado + "/acoes",
                Map.of("tipo", "RETIRADA_NEGATIVACAO", "data", hoje.toString(), "protocolo", "SCPC-123"));
        assertThat(retirada.getStatus()).isEqualTo(200);
        assertThat(jdbc.sql("select count(*) from associado where id = :id and negativacao is null")
                        .param("id", negativado)
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
        assertThat(jdbc.sql("select situacao from pendencia where associado_id = :a"
                                + " and regra = 'RETIRAR_PROTESTO_NEGATIVACAO'")
                        .param("a", negativado)
                        .query(String.class)
                        .single())
                .isEqualTo("RESOLVIDA");
    }

    // ------------------------------------------------------------------ movimentos

    @Test
    void voltarExigeJustificativaEColunaDeAcaoExigeAAcaoNegativadoExcluiDaUsinaPorInadimplencia() {
        String email = emailUnico("adm");
        long autor = criarAtivo(email, Perfil.ADMINISTRADOR).getId();
        Navegador admin = logado(email);
        long associado = associadoComUc(admin)[0];
        vencidaGdash(associado, hoje.minusDays(61), "200.00");
        sincronizar(admin);
        JsonNode cartao = cartao(admin, associado);
        long caso = cartao.get("id").asLong();
        // Sem marca: nunca numa coluna de ação. D+61 entra no aviso de negativação; o selo aponta Negativado.
        assertThat(cartao.get("coluna").asString()).isEqualTo("AVISO_NEGATIVACAO");
        assertThat(cartao.get("colunaSugerida").asString()).isEqualTo("NEGATIVADO");
        assertThat(cartao.get("atrasadoNaRegua").asBoolean()).isTrue();
        assertThat(cartao.get("marcas")).isEmpty();

        MockHttpServletResponse semJustificativa = mover(admin, caso, cartao, Map.of("destino", "AVISO_PROTESTO"));
        assertThat(semJustificativa.getStatus()).isEqualTo(400);
        assertThat(corpo(semJustificativa).get("campos").has("justificativa")).isTrue();
        MockHttpServletResponse voltou = mover(
                admin,
                caso,
                cartao,
                Map.of("destino", "AVISO_PROTESTO", "justificativa", "Aviso de negativação ainda não foi enviado"));
        assertThat(voltou.getStatus()).isEqualTo(200);
        cartao = corpo(voltou).get("cartao");
        assertThat(cartao.get("atrasadoNaRegua").asBoolean()).isTrue();

        // Versão antiga: conflito.
        MockHttpServletResponse antiga = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/movimento", Map.of("versao", 0, "destino", "NEGATIVADO"));
        assertThat(antiga.getStatus()).isEqualTo(409);

        MockHttpServletResponse semAcao = mover(admin, caso, cartao, Map.of("destino", "NEGATIVADO"));
        assertThat(semAcao.getStatus()).isEqualTo(400);
        assertThat(corpo(semAcao).get("campos").has("acao")).isTrue();
        MockHttpServletResponse negativou = mover(
                admin,
                caso,
                cartao,
                Map.of(
                        "destino",
                        "NEGATIVADO",
                        "acao",
                        Map.of("data", hoje.toString(), "protocolo", "SCPC-9", "custo", "12.50")));
        assertThat(negativou.getStatus()).isEqualTo(200);
        assertThat(acoes(corpo(negativou))).containsExactly("NEGATIVACAO_SCPC", "EXCLUSAO_USINA");
        assertThat(corpo(negativou).at("/cartao/marcas/0").asString()).isEqualTo("SCPC");

        JsonNode ficha = corpo(admin.get("/api/v1/associados/" + associado));
        assertThat(ficha.at("/comercial/descadastrar").asBoolean()).isTrue();
        assertThat(ficha.at("/comercial/motivoDescadastrar").asString()).isEqualTo("INADIMPLENCIA");
        assertThat(pendencias(associado, "DESCADASTRAR"))
                .singleElement()
                .satisfies(d -> assertThat(d).startsWith("Descadastrar por inadimplência"));
        JsonNode porMotivo = corpo(admin.get("/api/v1/associados?descadastrar=INADIMPLENCIA&tamanho=100&busca="
                + ficha.get("nome").asString()));
        assertThat(porMotivo.get("itens")).singleElement().satisfies(i -> {
            assertThat(i.get("id").asLong()).isEqualTo(associado);
            assertThat(i.get("motivoDescadastrar").asString()).isEqualTo("INADIMPLENCIA");
        });
        assertThat(corpo(admin.get("/api/v1/associados?descadastrar=CANCELAMENTO&tamanho=100"))
                        .get("itens"))
                .noneMatch(i -> i.get("id").asLong() == associado);

        // Retrocesso e exclusão da usina vão para o relatório de revisão do administrador.
        JsonNode revisao = corpo(admin.get("/api/v1/auditoria/financeiro?de=" + hoje + "&ate=" + hoje + "&usuarioId="
                + autor + "&tipo=RETROCESSO_INADIMPLENCIA&tipo=EXCLUSAO_USINA"));
        Map<String, JsonNode> porTipo = new HashMap<>();
        revisao.get("itens").forEach(i -> porTipo.put(i.get("tipo").asString(), i));
        assertThat(porTipo).containsOnlyKeys("RETROCESSO_INADIMPLENCIA", "EXCLUSAO_USINA");
        assertThat(porTipo.get("RETROCESSO_INADIMPLENCIA").get("motivo").asString())
                .isEqualTo("Aviso de negativação/rescisão → Aviso de protesto:"
                        + " Aviso de negativação ainda não foi enviado");
        assertThat(porTipo.get("EXCLUSAO_USINA").get("referencia").asString()).isEqualTo("CASO-" + caso);
    }

    @Test
    void acordoRegistraParcelasELembretesFicaForaDaReguaEDaEntradaAutomaticaEMarcaAtraso() {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        vencidaGdash(associado, hoje.minusDays(20), "300.00");
        sincronizar(admin);
        JsonNode cartao = cartao(admin, associado);
        long caso = cartao.get("id").asLong();

        MockHttpServletResponse semParcelas =
                mover(admin, caso, cartao, Map.of("destino", "EM_ACORDO", "acao", Map.of("data", hoje.toString())));
        assertThat(semParcelas.getStatus()).isEqualTo(400);
        assertThat(corpo(semParcelas).get("campos").has("parcelas")).isTrue();

        MockHttpServletResponse acordo = mover(
                admin,
                caso,
                cartao,
                Map.of(
                        "destino",
                        "EM_ACORDO",
                        "acao",
                        Map.of("data", hoje.toString(), "observacao", "Acordo por telefone"),
                        "parcelas",
                        List.of(
                                Map.of("vencimento", hoje.plusDays(30).toString(), "valor", "150.00"),
                                Map.of("vencimento", hoje.minusDays(1).toString(), "valor", "150.00"))));
        assertThat(acordo.getStatus()).isEqualTo(200);
        JsonNode detalhe = corpo(acordo);
        assertThat(detalhe.get("parcelas")).hasSize(2);
        assertThat(detalhe.at("/parcelas/0/vencimento").asString())
                .isEqualTo(hoje.minusDays(1).toString());
        assertThat(detalhe.get("lembretes")).hasSize(2);
        assertThat(detalhe.at("/cartao/acordoEmAtraso").asBoolean()).isTrue();
        assertThat(detalhe.at("/cartao/contatarHoje").asBoolean()).isFalse();
        assertThat(detalhe.at("/cartao/atrasadoNaRegua").asBoolean()).isFalse();
        assertThat(ids(corpo(admin.get("/api/v1/inadimplencia/quadro?acordoEmAtraso=true"))))
                .contains(associado);

        // Mais cobrança vencida: a entrada automática não recria nem move o caso em acordo.
        vencidaGdash(associado, hoje.minusDays(90), "10.00");
        sincronizar(admin);
        cartao = cartao(admin, associado);
        assertThat(cartao.get("id").asLong()).isEqualTo(caso);
        assertThat(cartao.get("coluna").asString()).isEqualTo("EM_ACORDO");
        assertThat(cartao.get("dias").asLong()).isEqualTo(90);
        assertThat(cartao.get("atrasadoNaRegua").asBoolean()).isFalse();

        // "Pagou" na parcela atrasada: o selo sai.
        long atrasada = detalhe.at("/parcelas/0/id").asLong();
        MockHttpServletResponse pagou = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/parcelas/" + atrasada + "/pagamento",
                Map.of("data", hoje.toString()));
        assertThat(pagou.getStatus()).isEqualTo(200);
        assertThat(corpo(pagou).at("/cartao/acordoEmAtraso").asBoolean()).isFalse();
        assertThat(corpo(pagou).get("lembretes")).hasSize(1);
        assertThat(admin.post("/api/v1/inadimplencia/casos/" + caso + "/parcelas/" + atrasada + "/pagamento", Map.of())
                        .getStatus())
                .isEqualTo(409);

        // Voltar para a régua é decisão da pessoa, com justificativa; os lembretes das parcelas param.
        cartao = corpo(pagou).get("cartao");
        assertThat(mover(admin, caso, cartao, Map.of("destino", "EM_COBRANCA")).getStatus())
                .isEqualTo(400);
        MockHttpServletResponse voltou = mover(
                admin,
                caso,
                cartao,
                Map.of("destino", "AVISO_PROTESTO", "justificativa", "Acordo descumprido na segunda parcela"));
        assertThat(voltou.getStatus()).isEqualTo(200);
        assertThat(corpo(voltou).get("lembretes")).isEmpty();
        assertThat(corpo(voltou).at("/cartao/atrasadoNaRegua").asBoolean()).isTrue();
    }

    @Test
    void prescritoExigeConfirmacaoEAbrePendenciaDeRetiradaSeProtestado() {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        jdbc.sql("update associado set negativacao = 'PROTESTO', negativado_em = :d where id = :id")
                .param("d", hoje.minusYears(4))
                .param("id", associado)
                .update();
        vencidaGdash(associado, hoje.minusDays(1_830), "90.00");
        sincronizar(admin);
        JsonNode cartao = cartao(admin, associado);
        long caso = cartao.get("id").asLong();
        assertThat(cartao.get("coluna").asString()).isEqualTo("PROTESTADO");
        assertThat(cartao.get("colunaSugerida").asString()).isEqualTo("PRESCRITO");

        MockHttpServletResponse semConfirmar = mover(admin, caso, cartao, Map.of("destino", "PRESCRITO"));
        assertThat(semConfirmar.getStatus()).isEqualTo(400);
        assertThat(corpo(semConfirmar).get("campos").has("confirmarPrescricao")).isTrue();
        MockHttpServletResponse prescrito =
                mover(admin, caso, cartao, Map.of("destino", "PRESCRITO", "confirmarPrescricao", true));
        assertThat(prescrito.getStatus()).isEqualTo(200);
        assertThat(acoes(corpo(prescrito))).containsExactly("PRESCRICAO");
        assertThat(corpo(prescrito).at("/cartao/contatarHoje").asBoolean()).isFalse();
        assertThat(pendencias(associado, "RETIRAR_PROTESTO_NEGATIVACAO"))
                .singleElement()
                .satisfies(d -> assertThat(d).contains("prescreveu"));
    }

    // ------------------------------------------------------------------ contato e cobrança diária

    @Test
    void contatarHojeSoEmDiaUtilNasColunasDaReguaEPromessaCriaLembrete() {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        vencidaGdash(associado, hoje.minusDays(5), "40.00");
        sincronizar(admin);
        JsonNode cartao = cartao(admin, associado);
        long caso = cartao.get("id").asLong();
        boolean util = calendario.diaUtil(hoje);
        assertThat(corpo(admin.get("/api/v1/inadimplencia/quadro"))
                        .get("diaUtil")
                        .asBoolean())
                .isEqualTo(util);
        assertThat(cartao.get("contatarHoje").asBoolean()).isEqualTo(util);
        assertThat(ids(corpo(admin.get("/api/v1/inadimplencia/quadro?contatarHoje=true")))
                        .contains(associado))
                .isEqualTo(util);

        MockHttpServletResponse promessaSemData = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/contatos",
                Map.of("canal", "WHATSAPP", "tipo", "COBRANCA_DIARIA", "resultado", "PROMESSA_PAGAMENTO"));
        assertThat(promessaSemData.getStatus()).isEqualTo(400);
        MockHttpServletResponse promessa = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/contatos",
                Map.of(
                        "canal", "WHATSAPP",
                        "tipo", "COBRANCA_DIARIA",
                        "resultado", "PROMESSA_PAGAMENTO",
                        "promessaData", hoje.plusDays(3).toString(),
                        "observacao", "Paga na sexta"));
        assertThat(promessa.getStatus()).isEqualTo(200);
        cartao = corpo(promessa).get("cartao");
        assertThat(cartao.get("contatarHoje").asBoolean()).isFalse();
        assertThat(cartao.get("ultimoContatoCanal").asString()).isEqualTo("WHATSAPP");
        assertThat(cartao.get("promessaPendente").asBoolean()).isTrue();
        assertThat(cartao.get("promessaVencida").asBoolean()).isFalse();
        assertThat(cartao.get("proximoLembrete").asString())
                .isEqualTo(hoje.plusDays(3).toString());

        // A data prometida passou sem pagamento: "promessa vencida".
        jdbc.sql("update inad_lembrete set data = :d where caso_id = :c")
                .param("d", hoje.minusDays(1))
                .param("c", caso)
                .update();
        assertThat(ids(corpo(admin.get("/api/v1/inadimplencia/quadro?promessaVencida=true"))))
                .contains(associado);
        // "Pagou" encerra a promessa.
        MockHttpServletResponse pagou = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/contatos",
                Map.of("canal", "TELEFONE", "tipo", "COBRANCA_DIARIA", "resultado", "PAGOU"));
        assertThat(corpo(pagou).at("/cartao/promessaPendente").asBoolean()).isFalse();
        assertThat(corpo(pagou).get("lembretes")).isEmpty();

        // Responsável e o recorte "sem responsável".
        String outro = emailUnico("fin");
        long financeiro = criarAtivo(outro, Perfil.FINANCEIRO).getId();
        cartao = corpo(pagou).get("cartao");
        MockHttpServletResponse atribuido = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/responsavel",
                Map.of("versao", cartao.get("versao").asLong(), "responsavelId", financeiro));
        assertThat(atribuido.getStatus()).isEqualTo(200);
        assertThat(corpo(atribuido).at("/cartao/responsavel/id").asLong()).isEqualTo(financeiro);
        assertThat(ids(corpo(admin.get("/api/v1/inadimplencia/quadro?semResponsavel=true"))))
                .doesNotContain(associado);
        assertThat(ids(corpo(admin.get("/api/v1/inadimplencia/quadro?responsavelId=" + financeiro))))
                .containsExactly(associado);
    }

    // ------------------------------------------------------------------ data informada do contato (11/12/2026)

    @Test
    void contatoComDataInformadaValeParaOContatarHojeEGuardaQuandoFoiRegistrado() {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        vencidaGdash(associado, hoje.minusDays(10), "30.00");
        sincronizar(admin);
        long caso = caso(associado);
        jdbc.sql("update inad_caso set aberto_em = :a where id = :c")
                .param("a", java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(3))))
                .param("c", caso)
                .update();
        boolean util = calendario.diaUtil(hoje);
        String url = "/api/v1/inadimplencia/casos/" + caso + "/contatos";
        java.time.Instant agora = java.time.Instant.now();

        MockHttpServletResponse futuro = admin.post(
                url,
                Map.of(
                        "canal", "TELEFONE",
                        "tipo", "COBRANCA_DIARIA",
                        "resultado", "SEM_RESPOSTA",
                        "ocorridoEm", agora.plus(java.time.Duration.ofHours(2)).toString()));
        assertThat(futuro.getStatus()).isEqualTo(400);
        MockHttpServletResponse antesDaAbertura = admin.post(
                url,
                Map.of(
                        "canal", "TELEFONE",
                        "tipo", "COBRANCA_DIARIA",
                        "resultado", "SEM_RESPOSTA",
                        "ocorridoEm", agora.minus(java.time.Duration.ofDays(5)).toString()));
        assertThat(antesDaAbertura.getStatus()).isEqualTo(400);
        assertThat(corpo(antesDaAbertura).get("campos").has("ocorridoEm")).isTrue();

        // Contato de dois dias atrás: não conta como contato de hoje.
        java.time.Instant anteontem = agora.minus(java.time.Duration.ofDays(2));
        MockHttpServletResponse passado = admin.post(
                url,
                Map.of(
                        "canal", "TELEFONE",
                        "tipo", "COBRANCA_DIARIA",
                        "resultado", "SEM_RESPOSTA",
                        "ocorridoEm", anteontem.toString()));
        assertThat(passado.getStatus()).isEqualTo(200);
        JsonNode detalhe = corpo(passado);
        assertThat(detalhe.at("/cartao/contatarHoje").asBoolean()).isEqualTo(util);
        // O histórico segue o momento informado: o contato de anteontem vem antes da entrada.
        assertThat(tipos(detalhe)).containsExactly("CONTATO", "ENTRADA");
        JsonNode contato = detalhe.at("/eventos/0");
        assertThat(java.time.Instant.parse(contato.get("ocorridoEm").asString()))
                .isBetween(anteontem.minusSeconds(1), anteontem.plusSeconds(1));
        assertThat(java.time.Instant.parse(contato.get("registradoEm").asString()))
                .isAfterOrEqualTo(agora.minusSeconds(5));

        // Sem data: agora, e o caso sai do "contatar hoje".
        MockHttpServletResponse hojeMesmo =
                admin.post(url, Map.of("canal", "TELEFONE", "tipo", "COBRANCA_DIARIA", "resultado", "SEM_RESPOSTA"));
        assertThat(corpo(hojeMesmo).at("/cartao/contatarHoje").asBoolean()).isFalse();
    }

    // ------------------------------------------------------------------ exportação (etapa 4)

    @Test
    void exportaOsCasosDoFiltroEmCsvSemVirarFormula() throws Exception {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        vencidaGdash(associado, hoje.minusDays(50), "80.00");
        sincronizar(admin);
        String nome = jdbc.sql("select nome from associado where id = :a")
                .param("a", associado)
                .query(String.class)
                .single();

        MockHttpServletResponse csv = admin.get("/api/v1/inadimplencia/exportacao?diasMinimo=45&diasMaximo=55");
        assertThat(csv.getStatus()).isEqualTo(200);
        assertThat(csv.getHeader("Content-Disposition")).contains("inadimplencia.csv");
        String texto = csv.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(texto).startsWith("associado;ucs;investidor;");
        String linha = texto.lines().filter(l -> l.contains(nome)).findFirst().orElseThrow();
        assertThat(linha).contains(";Aviso de protesto;Protestado;sim;").contains(";50;80.00;");

        // Fora do filtro de dias: não sai.
        assertThat(admin.get("/api/v1/inadimplencia/exportacao?diasMinimo=60")
                        .getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .doesNotContain(nome);

        // Nome que começa com "=" vai com apóstrofo.
        jdbc.sql("update associado set nome = '=SOMA(1;2)' where id = :a")
                .param("a", associado)
                .update();
        assertThat(admin.get("/api/v1/inadimplencia/exportacao?diasMinimo=45&diasMaximo=55")
                        .getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .contains("\"'=SOMA(1;2)\"");

        Navegador vendas = logado(criarAtivoEmail(Perfil.VENDAS));
        assertThat(vendas.get("/api/v1/inadimplencia/exportacao").getStatus()).isEqualTo(403);
    }

    private String criarAtivoEmail(Perfil perfil) {
        String email = emailUnico("csv");
        criarAtivo(email, perfil);
        return email;
    }

    // ------------------------------------------------------------------ correção da entrada (11/12/2026)

    @Test
    void casoQueEntrouSozinhoNumaColunaDeAcaoVoltaParaOAvisoComRegistroOComAcaoFica() {
        Navegador admin = administrador();
        long sozinho = associadoComUc(admin)[0];
        long comAcao = associadoComUc(admin)[0];
        vencidaGdash(sozinho, hoje.minusDays(200), "60.00");
        vencidaGdash(comAcao, hoje.minusDays(70), "60.00");
        // Casos criados pela regra anterior: entrada sozinha, sem marca, direto na coluna de ação.
        long casoSozinho = casoAntigo(sozinho, "COBRANCA_JUDICIAL", hoje.minusDays(200));
        long casoComAcao = casoAntigo(comAcao, "NEGATIVADO", hoje.minusDays(70));
        jdbc.sql("insert into inad_evento (caso_id, tipo, acao, data_referencia, autor_usuario_id, ocorrido_em)"
                        + " values (:c, 'ACAO', 'NEGATIVACAO_SCPC', :d, null, now(6))")
                .param("c", casoComAcao)
                .param("d", hoje)
                .update();

        sincronizar(admin);
        JsonNode corrigido = corpo(admin.get("/api/v1/inadimplencia/casos/" + casoSozinho));
        assertThat(corrigido.at("/cartao/coluna").asString()).isEqualTo("AVISO_JUDICIAL");
        assertThat(corrigido.at("/cartao/colunaSugerida").asString()).isEqualTo("COBRANCA_JUDICIAL");
        assertThat(corrigido.at("/cartao/atrasadoNaRegua").asBoolean()).isTrue();
        assertThat(tipos(corrigido)).containsExactly("ENTRADA", "MOVIMENTO");
        JsonNode movimento = corrigido.at("/eventos/1");
        assertThat(movimento.get("colunaDe").asString()).isEqualTo("COBRANCA_JUDICIAL");
        assertThat(movimento.get("colunaPara").asString()).isEqualTo("AVISO_JUDICIAL");
        assertThat(movimento.get("retrocesso").asBoolean()).isFalse();
        assertThat(movimento.has("autor") && !movimento.get("autor").isNull()).isFalse();
        assertThat(movimento.get("detalhe").asString()).startsWith("Correção da entrada automática");
        assertThat(corpo(admin.get("/api/v1/inadimplencia/casos/" + casoComAcao))
                        .at("/cartao/coluna")
                        .asString())
                .isEqualTo("NEGATIVADO");

        // Idempotente: a próxima sincronização não registra de novo.
        sincronizar(admin);
        assertThat(tipos(corpo(admin.get("/api/v1/inadimplencia/casos/" + casoSozinho))))
                .containsExactly("ENTRADA", "MOVIMENTO");
    }

    private long casoAntigo(long associado, String coluna, LocalDate referencia) {
        jdbc.sql(
                        "insert into inad_caso (associado_id, coluna, situacao, vencimento_referencia, coluna_desde, aberto_em)"
                                + " values (:a, :c, 'ABERTO', :d, now(6), now(6))")
                .param("a", associado)
                .param("c", coluna)
                .param("d", referencia)
                .update();
        long caso = caso(associado);
        jdbc.sql("insert into inad_evento (caso_id, tipo, coluna_para, detalhe, ocorrido_em)"
                        + " values (:c, 'ENTRADA', :col, :d, now(6))")
                .param("c", caso)
                .param("col", coluna)
                .param("d", "Cobrança vencida desde " + referencia + " (D+0)")
                .update();
        return caso;
    }

    // ------------------------------------------------------------------ permissões

    @Test
    void financeiroTrataVendasNaoVeEQuemSoConsultaNaoMove() {
        Navegador admin = administrador();
        long associado = associadoComUc(admin)[0];
        vencidaGdash(associado, hoje.minusDays(3), "25.00");
        sincronizar(admin);
        long caso = caso(associado);

        String fin = emailUnico("fin");
        criarAtivo(fin, Perfil.FINANCEIRO);
        Navegador financeiro = logado(fin);
        assertThat(financeiro.get("/api/v1/inadimplencia/quadro").getStatus()).isEqualTo(200);
        assertThat(financeiro
                        .post(
                                "/api/v1/inadimplencia/casos/" + caso + "/contatos",
                                Map.of("canal", "EMAIL", "tipo", "COBRANCA_DIARIA", "resultado", "SEM_RESPOSTA"))
                        .getStatus())
                .isEqualTo(200);

        String ven = emailUnico("ven");
        criarAtivo(ven, Perfil.VENDAS);
        Navegador vendas = logado(ven);
        assertThat(vendas.get("/api/v1/inadimplencia/quadro").getStatus()).isEqualTo(403);
        assertThat(vendas.get("/api/v1/inadimplencia/casos/" + caso).getStatus())
                .isEqualTo(403);

        Navegador consulta = comPermissoes(Permissao.INADIMPLENCIA_CONSULTAR);
        assertThat(consulta.get("/api/v1/inadimplencia/casos/" + caso).getStatus())
                .isEqualTo(200);
        assertThat(consulta.post("/api/v1/inadimplencia/sincronizacao", Map.of())
                        .getStatus())
                .isEqualTo(403);
        assertThat(consulta.post(
                                "/api/v1/inadimplencia/casos/" + caso + "/contatos",
                                Map.of("canal", "EMAIL", "tipo", "COBRANCA_DIARIA", "resultado", "SEM_RESPOSTA"))
                        .getStatus())
                .isEqualTo(403);
    }

    // ------------------------------------------------------------------ apoio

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
                .param("valor", new java.math.BigDecimal(valor))
                .update();
        return jdbc.sql("select id from cobranca_gdash where gdash_id = :g")
                .param("g", gdashId)
                .query(Long.class)
                .single();
    }

    private void pagar(long cobrancaGdash) {
        jdbc.sql("update cobranca_gdash set situacao = 'PAGA' where id = :id")
                .param("id", cobrancaGdash)
                .update();
    }

    private JsonNode cartao(Navegador admin, long associado) {
        return corpo(admin.get("/api/v1/inadimplencia/casos/" + caso(associado)))
                .get("cartao");
    }

    private long caso(long associado) {
        return caso(associado, "ABERTO");
    }

    private long caso(long associado, String situacao) {
        return jdbc.sql("select max(id) from inad_caso where associado_id = :a and situacao = :s")
                .param("a", associado)
                .param("s", situacao)
                .query(Long.class)
                .single();
    }

    private MockHttpServletResponse mover(Navegador admin, long caso, JsonNode cartao, Map<String, Object> corpo) {
        Map<String, Object> pedido = new HashMap<>(corpo);
        pedido.put("versao", cartao.get("versao").asLong());
        return admin.post("/api/v1/inadimplencia/casos/" + caso + "/movimento", pedido);
    }

    private static List<Long> ids(JsonNode quadro) {
        List<Long> ids = new ArrayList<>();
        quadro.get("cartoes").forEach(c -> ids.add(c.get("associadoId").asLong()));
        return ids;
    }

    private static List<String> tipos(JsonNode detalhe) {
        List<String> tipos = new ArrayList<>();
        detalhe.get("eventos").forEach(e -> tipos.add(e.get("tipo").asString()));
        return tipos;
    }

    private static List<String> acoes(JsonNode detalhe) {
        List<String> acoes = new ArrayList<>();
        detalhe.get("eventos").forEach(e -> {
            if ("ACAO".equals(e.get("tipo").asString())) {
                acoes.add(e.get("acao").asString());
            }
        });
        return acoes;
    }

    private List<String> pendencias(long associado, String regra) {
        return jdbc.sql(
                        "select descricao from pendencia where associado_id = :a and regra = :r and situacao = 'ABERTA'")
                .param("a", associado)
                .param("r", regra)
                .query(String.class)
                .list();
    }
}

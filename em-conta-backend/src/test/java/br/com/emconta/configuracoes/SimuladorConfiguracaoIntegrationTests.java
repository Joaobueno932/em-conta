package br.com.emconta.configuracoes;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Configuração do simulador: versão inicial da planilha, versões novas com auditoria por campo e permissões. */
class SimuladorConfiguracaoIntegrationTests extends ApiIntegracao {

    private static final String URL = "/api/v1/configuracoes/simulador";

    @Test
    void versaoInicialTemOsValoresDaPlanilhaDoSimulador() {
        Navegador admin = administrador();
        JsonNode v1 = corpo(admin.get(URL + "/versoes/1"));
        assertThat(v1.get("configuracao")).isEqualTo(json.valueToTree(ConfiguracaoSimulador.padrao()));
        assertThat(v1.get("criadaPor").isNull()).isTrue();
        assertThat(v1.get("justificativa").asString()).contains("planilha");
        // O formato JSON é o do simulador original.
        assertThat(v1.at("/configuracao/bandeiras/VERMELHA_P2").asDouble()).isEqualTo(0.07877);
        assertThat(v1.at("/configuracao/consumoMinimo/TRIFASICO").asDouble()).isEqualTo(100);
        assertThat(v1.at("/configuracao/tarifas/baixaTensao/semImposto").asDouble())
                .isEqualTo(0.9866);
        assertThat(v1.at("/configuracao/tarifas/baixaTensaoB4/semImposto").asDouble())
                .isEqualTo(0.7204);
        assertThat(ConfiguracaoSimulador.padrao().validar()).isEmpty();
        assertThat(admin.get(URL + "/versoes/999999").getStatus()).isEqualTo(404);
    }

    @Test
    void alterarGravaVersaoNovaAuditaCadaCampoERecusaVersaoDesatualizada() {
        Navegador admin = administrador();
        JsonNode vigente = corpo(admin.get(URL));
        // A edição parte da mais recente (outro teste pode ter deixado uma agendada).
        JsonNode ultima = corpo(admin.get(URL + "/versoes")).get(0);
        int versao = ultima.get("versao").asInt();
        String desde = ultima.get("vigenteDesde").asString();
        // A versão nova vale hoje se a data de início não for futura (outro teste pode ter agendado uma).
        boolean valeHoje = !java.time.LocalDate.parse(desde).isAfter(java.time.LocalDate.now());
        ObjectNode nova = (ObjectNode) vigente.get("configuracao").deepCopy();
        int validade = nova.get("validadePropostaDias").asInt() == 45 ? 46 : 45;
        nova.put("validadePropostaDias", validade);
        ((ObjectNode) nova.get("cosipDemais").get(0)).put("valor", 3.5);

        MockHttpServletResponse semJustificativa = admin.put(
                URL, Map.of("vigenteDesde", desde, "versao", versao, "configuracao", nova, "justificativa", " "));
        assertThat(semJustificativa.getStatus()).isEqualTo(400);

        ObjectNode invalida = nova.deepCopy();
        invalida.put("descontoPadrao", 1.0);
        MockHttpServletResponse desconto = admin.put(
                URL,
                Map.of(
                        "vigenteDesde",
                        desde,
                        "versao",
                        versao,
                        "configuracao",
                        invalida,
                        "justificativa",
                        "Teste inválido"));
        assertThat(desconto.getStatus()).isEqualTo(400);
        assertThat(corpo(desconto).toString()).contains("descontoPadrao");

        ObjectNode foraDeOrdem = nova.deepCopy();
        ((ObjectNode) foraDeOrdem.get("cosipResidencial").get(1)).put("maximo", 50);
        assertThat(corpo(admin.put(
                                URL,
                                Map.of(
                                        "vigenteDesde",
                                        desde,
                                        "versao",
                                        versao,
                                        "configuracao",
                                        foraDeOrdem,
                                        "justificativa",
                                        "Fora de ordem")))
                        .toString())
                .contains("ordem crescente");

        MockHttpServletResponse gravada = admin.put(
                URL,
                Map.of(
                        "vigenteDesde",
                        desde,
                        "versao",
                        versao,
                        "configuracao",
                        nova,
                        "justificativa",
                        "Validade nova"));
        assertThat(gravada.getStatus()).isEqualTo(200);
        JsonNode v = corpo(gravada);
        assertThat(v.get("versao").asInt()).isEqualTo(versao + 1);
        assertThat(v.get("vigente").asBoolean()).isEqualTo(valeHoje);
        assertThat(v.at("/configuracao/validadePropostaDias").asInt()).isEqualTo(validade);
        assertThat(v.at("/criadaPor/nome").asString()).startsWith("Pessoa ");

        // Só os campos alterados entram na auditoria, com antes e depois.
        List<JsonNode> auditoria = auditoria(admin, "VERSAO_" + (versao + 1));
        assertThat(auditoria)
                .extracting(r -> r.get("campo").asString())
                .containsExactlyInAnyOrder("validadePropostaDias", "cosipDemais[0].valor");
        JsonNode cosip = auditoria.stream()
                .filter(r -> r.get("campo").asString().equals("cosipDemais[0].valor"))
                .findFirst()
                .orElseThrow();
        assertThat(cosip.get("depois").asString()).isEqualTo("3.5");
        assertThat(cosip.get("justificativa").asString()).isEqualTo("Validade nova");

        // Quem leu a versão anterior não sobrescreve.
        MockHttpServletResponse conflito = admin.put(
                URL,
                Map.of("vigenteDesde", desde, "versao", versao, "configuracao", nova, "justificativa", "Atrasada"));
        assertThat(conflito.getStatus()).isEqualTo(409);

        // Sem mudança: devolve a vigente, sem versão nova.
        assertThat(corpo(admin.put(
                                URL,
                                Map.of(
                                        "vigenteDesde",
                                        desde,
                                        "versao",
                                        versao + 1,
                                        "configuracao",
                                        nova,
                                        "justificativa",
                                        "Igual")))
                        .get("versao")
                        .asInt())
                .isEqualTo(versao + 1);

        // A versão anterior continua como estava; o histórico lista as duas.
        JsonNode anterior = corpo(admin.get(URL + "/versoes/" + versao));
        assertThat(anterior.get("vigente").asBoolean())
                .isEqualTo(!valeHoje && anterior.get("vigente").asBoolean());
        assertThat(anterior.get("configuracao")).isEqualTo(vigente.get("configuracao"));
        JsonNode versoes = corpo(admin.get(URL + "/versoes"));
        assertThat(versoes.get(0).get("versao").asInt()).isEqualTo(versao + 1);
        assertThat(versoes.get(0).get("vigente").asBoolean()).isEqualTo(valeHoje);
        assertThat(versoes.get(1).get("versao").asInt()).isEqualTo(versao);

        // Volta às tarifas e valores da planilha para não afetar outros testes.
        admin.put(
                URL,
                Map.of(
                        "vigenteDesde",
                        desde,
                        "versao",
                        versao + 1,
                        "configuracao",
                        json.valueToTree(ConfiguracaoSimulador.padrao()),
                        "justificativa",
                        "Volta aos valores da planilha (teste)"));
    }

    @Test
    void versaoComInicioFuturoNaoValeHojeEApareceNoHistorico() {
        Navegador admin = administrador();
        JsonNode ultima = corpo(admin.get(URL + "/versoes")).get(0);
        JsonNode base = corpo(admin.get(URL + "/versoes/" + ultima.get("versao").asInt()));
        ObjectNode nova = (ObjectNode) base.get("configuracao").deepCopy();
        ((ObjectNode) nova.get("tarifas").get("baixaTensao")).put("semImposto", 1.1111);

        MockHttpServletResponse semData = admin.put(
                URL, Map.of("versao", ultima.get("versao").asInt(), "configuracao", nova, "justificativa", "Sem data"));
        assertThat(semData.getStatus()).isEqualTo(400);

        JsonNode agendada = corpo(admin.put(
                URL,
                Map.of(
                        "vigenteDesde",
                        "2099-01-01",
                        "versao",
                        ultima.get("versao").asInt(),
                        "configuracao",
                        nova,
                        "justificativa",
                        "Reajuste agendado (teste)")));
        assertThat(agendada.get("vigenteDesde").asString()).isEqualTo("2099-01-01");
        assertThat(agendada.get("vigente").asBoolean()).isFalse();
        // O simulador continua com a vigente hoje.
        assertThat(corpo(admin.get(URL))
                        .at("/configuracao/tarifas/baixaTensao/semImposto")
                        .asDouble())
                .isNotEqualTo(1.1111);
        assertThat(corpo(admin.get(URL + "/versoes")).get(0).get("vigenteDesde").asString())
                .isEqualTo("2099-01-01");
        // A data entra na auditoria.
        assertThat(auditoria(admin, "VERSAO_" + agendada.get("versao").asInt()))
                .extracting(r -> r.get("campo").asString())
                .contains("vigenteDesde", "tarifas.baixaTensao.semImposto");

        // Volta aos valores da planilha também a partir de 2099.
        admin.put(
                URL,
                Map.of(
                        "vigenteDesde",
                        "2099-01-01",
                        "versao",
                        agendada.get("versao").asInt(),
                        "configuracao",
                        json.valueToTree(ConfiguracaoSimulador.padrao()),
                        "justificativa",
                        "Volta aos valores da planilha (teste)"));
    }

    @Test
    void vendasLeAVigenteESoOAdministradorConfigura() {
        Navegador vendas = comPerfil(Perfil.VENDAS);
        assertThat(vendas.get(URL).getStatus()).isEqualTo(200);
        assertThat(vendas.get(URL + "/versoes").getStatus()).isEqualTo(403);
        assertThat(vendas.put(
                                URL,
                                Map.of(
                                        "vigenteDesde",
                                        "2026-04-08",
                                        "versao",
                                        1,
                                        "configuracao",
                                        Map.of(),
                                        "justificativa",
                                        "x"))
                        .getStatus())
                .isEqualTo(403);
        Navegador financeiro = comPerfil(Perfil.FINANCEIRO);
        assertThat(financeiro.get(URL).getStatus()).isEqualTo(403);
        Navegador creditos = comPerfil(Perfil.GESTAO_CREDITOS);
        assertThat(creditos.get(URL).getStatus()).isEqualTo(403);
    }

    private Navegador comPerfil(Perfil perfil) {
        String email = emailUnico(perfil.name().toLowerCase());
        criarAtivo(email, perfil);
        return logado(email);
    }

    private List<JsonNode> auditoria(Navegador admin, String referencia) {
        List<JsonNode> itens = new ArrayList<>();
        Map<String, String> vistos = new HashMap<>();
        corpo(admin.get("/api/v1/auditoria?area=SIMULADOR&tamanho=100"))
                .get("itens")
                .forEach(r -> {
                    if (referencia.equals(r.get("referencia").asString())
                            && vistos.put(r.get("tipo").asString() + r.get("id").asLong(), "") == null) {
                        itens.add(r);
                    }
                });
        return itens;
    }
}

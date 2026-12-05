package br.com.emconta.usinas;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Usuario;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * Complemento cadastral da usina (responsável, coordenadas, dados técnicos, tags e estimativa mensal), filtros da
 * listagem e dos vínculos, sobre MySQL real.
 */
class ComplementoUsinaIntegrationTests extends ApiIntegracao {

    private static final LocalDate HOJE = LocalDate.now(ZoneId.of("America/Campo_Grande"));

    @Test
    void gravaEDevolveOComplementoComAEstimativaIdentificada() {
        Navegador admin = administrador();
        Usuario responsavel = criarAtivo(emailUnico("resp-usina"));
        long instituicao = novaInstituicao();
        Map<String, Object> corpo = new HashMap<>(Map.of("nome", "Completa " + marca(), "instituicaoId", instituicao));
        corpo.put("responsavelId", responsavel.getId());
        corpo.put("coordenadas", Map.of("latitude", -20.46971234, "longitude", -54.6201));
        corpo.put("potenciaKwp", 1200.5);
        corpo.put("marcaInversores", "Fronius");
        corpo.put("quantidadeInversores", 4);
        corpo.put("recebeNovosClientes", false);
        corpo.put("tags", List.of("Solo", " solo ", "Leste"));
        corpo.put(
                "estimativaMensal",
                List.of(Map.of("mes", 1, "energiaKwh", 1000), Map.of("mes", 2, "energiaKwh", 1100.25)));

        MockHttpServletResponse criada = admin.post("/api/v1/usinas", corpo);
        assertThat(criada.getStatus()).isEqualTo(201);
        JsonNode u = corpo(criada);
        assertThat(u.get("responsavel").get("id").asLong()).isEqualTo(responsavel.getId());
        assertThat(u.get("coordenadas").get("latitude").decimalValue()).isEqualByComparingTo("-20.469712");
        assertThat(u.get("potenciaKwp").decimalValue()).isEqualByComparingTo("1200.5");
        assertThat(u.get("quantidadeInversores").asInt()).isEqualTo(4);
        assertThat(u.get("recebeNovosClientes").asBoolean()).isFalse();
        assertThat(textos(u.get("tags"))).containsExactly("Leste", "Solo");
        JsonNode estimativa = u.get("estimativaMensal");
        assertThat(estimativa.get("fonte").asString()).isEqualTo("LANCAMENTO_MANUAL");
        assertThat(estimativa.get("registradaPor").get("id").asLong()).isPositive();
        assertThat(estimativa.get("meses")).hasSize(2);
        assertThat(estimativa.get("meses").get(1).get("energiaKwh").decimalValue())
                .isEqualByComparingTo("1100.25");

        // Reenviar a mesma estimativa não muda autor nem instante; o PUT substitui o complemento inteiro.
        long id = u.get("id").asLong();
        Map<String, Object> edicao = new HashMap<>(corpo);
        edicao.put("versao", u.get("versao").asLong());
        edicao.put("tags", List.of("Leste"));
        JsonNode editada = corpo(admin.put("/api/v1/usinas/" + id, edicao));
        assertThat(editada.get("estimativaMensal").get("registradaEm").asString())
                .isEqualTo(estimativa.get("registradaEm").asString());
        assertThat(textos(editada.get("tags"))).containsExactly("Leste");

        Map<String, Object> semComplemento =
                new HashMap<>(Map.of("versao", editada.get("versao").asLong()));
        semComplemento.put("nome", u.get("nome").asString());
        semComplemento.put("instituicaoId", instituicao);
        JsonNode limpa = corpo(admin.put("/api/v1/usinas/" + id, semComplemento));
        assertThat(limpa.get("estimativaMensal").isNull()).isTrue();
        assertThat(limpa.get("recebeNovosClientes").asBoolean()).isTrue();
        assertThat(limpa.get("coordenadas").isNull()).isTrue();

        JsonNode historico = corpo(admin.get("/api/v1/usinas/" + id + "/historico"));
        List<String> campos = new ArrayList<>();
        historico
                .get("itens")
                .get(0)
                .get("alteracoes")
                .forEach(a -> campos.add(a.get("campo").asString()));
        assertThat(campos)
                .contains(
                        "responsavel",
                        "coordenadas",
                        "potenciaKwp",
                        "marcaInversores",
                        "quantidadeInversores",
                        "recebeNovosClientes",
                        "tags",
                        "estimativaMensal");
        JsonNode cadastro = historico.get("itens").get(2);
        assertThat(cadastro.get("acao").asString()).isEqualTo("USINA_CADASTRADA");
        cadastro.get("alteracoes").forEach(a -> {
            if (a.get("campo").asString().equals("estimativaMensal")) {
                assertThat(a.get("depois").asString()).isEqualTo("Jan 1000 kWh; Fev 1100.25 kWh");
            }
        });
    }

    @Test
    void validaCadaCampoDoComplemento() {
        Navegador admin = administrador();
        assertThat(campoComErro(admin, Map.of("coordenadas", Map.of("latitude", -20.4, "longitude", 200))))
                .isEqualTo("coordenadas");
        assertThat(campoComErro(admin, Map.of("coordenadas", Map.of("latitude", -20.4))))
                .isEqualTo("coordenadas");
        assertThat(campoComErro(admin, Map.of("potenciaKwp", 0))).isEqualTo("potenciaKwp");
        assertThat(campoComErro(admin, Map.of("potenciaKwp", 1.2345))).isEqualTo("potenciaKwp");
        assertThat(campoComErro(admin, Map.of("quantidadeInversores", 0))).isEqualTo("quantidadeInversores");
        assertThat(campoComErro(admin, Map.of("marcaInversores", "x".repeat(61))))
                .isEqualTo("marcaInversores");
        assertThat(campoComErro(admin, Map.of("estimativaMensal", List.of(Map.of("mes", 13, "energiaKwh", 1)))))
                .isEqualTo("estimativaMensal");
        assertThat(campoComErro(
                        admin,
                        Map.of(
                                "estimativaMensal",
                                List.of(Map.of("mes", 3, "energiaKwh", 1), Map.of("mes", 3, "energiaKwh", 2)))))
                .isEqualTo("estimativaMensal");
        assertThat(campoComErro(admin, Map.of("estimativaMensal", List.of(Map.of("mes", 4, "energiaKwh", -1)))))
                .isEqualTo("estimativaMensal.4");
        List<String> tags = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            tags.add("Tag " + i);
        }
        assertThat(campoComErro(admin, Map.of("tags", tags))).isEqualTo("tags");
        assertThat(campoComErro(admin, Map.of("responsavelId", 999_999_999))).isEqualTo("responsavelId");
    }

    @Test
    void responsavelDesativadoContinuaNaUsinaMasNaoEntraEmOutra() {
        Navegador admin = administrador();
        Usuario responsavel = criarAtivo(emailUnico("resp-desativado"));
        long instituicao = novaInstituicao();
        JsonNode usina = corpo(admin.post(
                "/api/v1/usinas",
                Map.of("nome", "Resp " + marca(), "instituicaoId", instituicao, "responsavelId", responsavel.getId())));
        jdbc.sql("update usuario set situacao = 'DESATIVADO', desativado_em = now(6) where id = :id")
                .param("id", responsavel.getId())
                .update();

        MockHttpServletResponse mantida = admin.put(
                "/api/v1/usinas/" + usina.get("id").asLong(),
                Map.of(
                        "versao",
                        usina.get("versao").asLong(),
                        "nome",
                        usina.get("nome").asString(),
                        "instituicaoId",
                        instituicao,
                        "responsavelId",
                        responsavel.getId()));
        assertThat(mantida.getStatus()).isEqualTo(200);
        assertThat(campoComErro(admin, Map.of("responsavelId", responsavel.getId())))
                .isEqualTo("responsavelId");
    }

    @Test
    void filtraPorCidadeResponsavelEUcsVinculadasEListaAsLocalidades() {
        Navegador admin = administrador();
        String marca = marca();
        String cidade = "Cidade " + marca;
        Usuario responsavel = criarAtivo(emailUnico("resp-filtro"));
        long comUc = criar(admin, Map.of("nome", "A " + marca, "cidade", cidade, "uf", "MS"));
        long semUc = criar(
                admin,
                Map.of("nome", "B " + marca, "cidade", cidade, "uf", "MS", "responsavelId", responsavel.getId()));
        criar(admin, Map.of("nome", "C " + marca, "cidade", "Outra " + marca, "uf", "MT"));
        admin.post(
                "/api/v1/usinas/" + comUc + "/vinculos",
                Map.of("ucId", associadoComUc(admin)[1], "inicio", HOJE.toString()));

        String base = "/api/v1/usinas?busca=" + marca;
        assertThat(ids(corpo(admin.get(base + "&cidade=" + cidade.toUpperCase()))))
                .containsExactly(comUc, semUc);
        assertThat(ids(corpo(admin.get(base + "&responsavelId=" + responsavel.getId()))))
                .containsExactly(semUc);
        assertThat(ids(corpo(admin.get(base + "&cidade=" + cidade + "&ucsVinculadas=COM"))))
                .containsExactly(comUc);
        assertThat(ids(corpo(admin.get(base + "&cidade=" + cidade + "&ucsVinculadas=SEM"))))
                .containsExactly(semUc);
        assertThat(admin.get(base + "&ucsVinculadas=TALVEZ").getStatus()).isEqualTo(400);
        JsonNode resumo = corpo(admin.get(base + "&responsavelId=" + responsavel.getId()))
                .get("itens")
                .get(0);
        assertThat(resumo.get("responsavel").get("nome").asString()).isEqualTo(responsavel.getNome());

        List<String> localidades = new ArrayList<>();
        corpo(admin.get("/api/v1/usinas/localidades"))
                .forEach(l -> localidades.add(
                        l.get("uf").asString() + "/" + l.get("cidade").asString()));
        assertThat(localidades).contains("MS/" + cidade, "MT/Outra " + marca);
    }

    @Test
    void vinculosFiltramPorBuscaConcessionariaEInicioNoServidor() {
        Navegador admin = administrador();
        long usina = criar(admin, Map.of("nome", "Vínculos " + marca()));
        long[] primeiro = associadoComUc(admin);
        long[] segundo = associadoComUc(admin);
        admin.post(
                "/api/v1/usinas/" + usina + "/vinculos",
                Map.of("ucId", primeiro[1], "inicio", HOJE.minusDays(40).toString()));
        admin.post("/api/v1/usinas/" + usina + "/vinculos", Map.of("ucId", segundo[1], "inicio", HOJE.toString()));
        String numero = corpo(admin.get("/api/v1/associados/" + primeiro[0] + "/ucs/" + primeiro[1]))
                .get("numero")
                .asString();
        String titular =
                corpo(admin.get("/api/v1/associados/" + segundo[0])).get("nome").asString();

        String base = "/api/v1/usinas/" + usina + "/vinculos?situacao=TODOS";
        assertThat(ucs(corpo(admin.get(base + "&busca=" + numero)))).containsExactly(primeiro[1]);
        assertThat(ucs(corpo(admin.get(base + "&busca=" + titular)))).containsExactly(segundo[1]);
        assertThat(corpo(admin.get(base + "&concessionaria=ENERGISA_MS"))
                        .get("totalItens")
                        .asLong())
                .isEqualTo(2);
        assertThat(corpo(admin.get(base + "&concessionaria=OUTRA"))
                        .get("totalItens")
                        .asLong())
                .isZero();
        assertThat(ucs(corpo(admin.get(base + "&inicioDesde=" + HOJE.minusDays(10)))))
                .containsExactly(segundo[1]);
        assertThat(admin.get(base + "&concessionaria=energisa ms").getStatus()).isEqualTo(400);
    }

    @Test
    void duplicidadeMostraALocalizacaoECandidataMostraQuemVinculou() {
        Navegador admin = administrador();
        String nome = "Duplicada " + marca();
        long existente = criar(admin, Map.of("nome", nome, "cidade", "Terenos", "uf", "MS"));
        JsonNode aviso = corpo(
                admin.post("/api/v1/usinas", Map.of("nome", nome.toUpperCase(), "instituicaoId", novaInstituicao())));
        assertThat(aviso.get("existentes").get(0).get("cidade").asString()).isEqualTo("Terenos");
        assertThat(aviso.get("existentes").get(0).get("uf").asString()).isEqualTo("MS");

        long[] uc = associadoComUc(admin);
        admin.post("/api/v1/usinas/" + existente + "/vinculos", Map.of("ucId", uc[1], "inicio", HOJE.toString()));
        String numero = corpo(admin.get("/api/v1/associados/" + uc[0] + "/ucs/" + uc[1]))
                .get("numero")
                .asString();
        JsonNode vigente = corpo(admin.get("/api/v1/vinculos-usina/ucs-candidatas?busca=" + numero))
                .get(0)
                .get("vinculoVigente");
        assertThat(vigente.get("criadoPor").get("nome").asString()).startsWith("Pessoa ");
        assertThat(vigente.get("criadoEm").asString()).isNotBlank();
    }

    // ---------------------------------------------------------------- apoio

    private String campoComErro(Navegador admin, Map<String, Object> extras) {
        Map<String, Object> corpo = new HashMap<>(extras);
        corpo.put("nome", "Inválida " + marca());
        corpo.put("instituicaoId", novaInstituicao());
        MockHttpServletResponse resposta = admin.post("/api/v1/usinas", corpo);
        assertThat(resposta.getStatus()).isEqualTo(400);
        return corpo(resposta).get("campos").properties().iterator().next().getKey();
    }

    private long criar(Navegador admin, Map<String, Object> dados) {
        Map<String, Object> corpo = new HashMap<>(dados);
        corpo.putIfAbsent("instituicaoId", novaInstituicao());
        MockHttpServletResponse resposta = admin.post("/api/v1/usinas", corpo);
        assertThat(resposta.getStatus()).isEqualTo(201);
        return corpo(resposta).get("id").asLong();
    }

    private static List<Long> ids(JsonNode pagina) {
        List<Long> ids = new ArrayList<>();
        pagina.get("itens").forEach(i -> ids.add(i.get("id").asLong()));
        return ids;
    }

    private static List<Long> ucs(JsonNode pagina) {
        List<Long> ids = new ArrayList<>();
        pagina.get("itens").forEach(v -> ids.add(v.get("uc").get("id").asLong()));
        return ids;
    }

    private static List<String> textos(JsonNode lista) {
        List<String> textos = new ArrayList<>();
        lista.forEach(t -> textos.add(t.asString()));
        return textos;
    }

    private static String marca() {
        return "T" + UUID.randomUUID().toString().substring(0, 8);
    }
}

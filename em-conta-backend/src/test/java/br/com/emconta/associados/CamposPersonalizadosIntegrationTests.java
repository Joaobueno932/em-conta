package br.com.emconta.associados;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * Campos personalizados do cadastro de associados ("Gerenciar campos personalizados", NA-05, AD-07). O
 * catálogo é compartilhado pelos testes: campos obrigatórios são excluídos ao fim de cada teste.
 */
class CamposPersonalizadosIntegrationTests extends ApiIntegracao {

    private static final String BASE = "/api/v1/associados/campos-personalizados";

    @Test
    void catalogoCriaEditaDesativaExcluiEReusaONome() {
        Navegador admin = administrador();
        String nome = "Segmento " + sufixo();

        JsonNode campo = criarCampo(admin, nome, "TEXTO_CURTO", false);
        assertThat(campo.get("ativo").asBoolean()).isTrue();
        long id = campo.get("id").asLong();
        assertThat(ids(corpo(admin.get(BASE)))).contains(id);

        MockHttpServletResponse repetido =
                admin.post(BASE, Map.of("nome", nome.toUpperCase(), "tipo", "DATA", "obrigatorio", false));
        assertThat(repetido.getStatus()).isEqualTo(409);
        assertThat(codigo(repetido)).isEqualTo("CAMPO_JA_CADASTRADO");

        long versao = campo.get("versao").asLong();
        MockHttpServletResponse editado = admin.put(
                BASE + "/" + id,
                Map.of(
                        "versao",
                        versao,
                        "nome",
                        nome,
                        "tipo",
                        "DATA",
                        "descricao",
                        "Data da vistoria",
                        "obrigatorio",
                        false));
        assertThat(editado.getStatus()).isEqualTo(200);
        assertThat(corpo(editado).get("tipo").asString())
                .as("sem valores, o tipo muda")
                .isEqualTo("DATA");
        assertThat(admin.put(BASE + "/" + id, Map.of("versao", versao, "nome", nome, "tipo", "DATA"))
                        .getStatus())
                .isEqualTo(409);

        long versaoAtual = corpo(editado).get("versao").asLong();
        JsonNode inativo = corpo(admin.post(BASE + "/" + id + "/desativacao", Map.of("versao", versaoAtual)));
        assertThat(inativo.get("ativo").asBoolean()).isFalse();
        JsonNode ativo = corpo(admin.post(
                BASE + "/" + id + "/ativacao",
                Map.of("versao", inativo.get("versao").asLong())));
        assertThat(ativo.get("ativo").asBoolean()).isTrue();

        assertThat(admin.post(
                                BASE + "/" + id + "/exclusao",
                                Map.of("versao", ativo.get("versao").asLong()))
                        .getStatus())
                .isEqualTo(204);
        assertThat(ids(corpo(admin.get(BASE)))).doesNotContain(id);
        assertThat(admin.put(BASE + "/" + id, Map.of("versao", 0, "nome", nome, "tipo", "DATA"))
                        .getStatus())
                .isEqualTo(404);
        assertThat(criarCampo(admin, nome, "TEXTO_CURTO", false).get("id").asLong())
                .as("nome de campo excluído pode ser reusado")
                .isNotEqualTo(id);
    }

    @Test
    void associadoGuardaValoresPeloTipoEPreservaOsDeCamposInativosEExcluidos() {
        Navegador admin = administrador();
        long data = criarCampo(admin, "Vistoria " + sufixo(), "DATA", false)
                .get("id")
                .asLong();
        long simNao = criarCampo(admin, "Documentação " + sufixo(), "SIM_NAO", false)
                .get("id")
                .asLong();
        JsonNode texto = criarCampo(admin, "Segmento " + sufixo(), "TEXTO_CURTO", false);
        long textoId = texto.get("id").asLong();

        Map<String, Object> novo = pj();
        novo.put(
                "camposPersonalizados",
                List.of(
                        Map.of("campoId", data, "valor", "2026-03-12"),
                        Map.of("campoId", simNao, "valor", "sim"),
                        Map.of("campoId", textoId, "valor", " Agronegócio — grãos ")));
        MockHttpServletResponse criado = admin.post("/api/v1/associados", novo);
        assertThat(criado.getStatus()).isEqualTo(201);
        long id = corpo(criado).get("id").asLong();
        Map<Long, String> valores = valores(corpo(criado));
        assertThat(valores).containsEntry(data, "2026-03-12").containsEntry(simNao, "SIM");
        assertThat(valores.get(textoId)).isEqualTo("Agronegócio — grãos");

        JsonNode registro = corpo(admin.get("/api/v1/associados/" + id + "/historico"))
                .get("itens")
                .get(0);
        assertThat(registro.toString())
                .contains("campoPersonalizado:" + texto.get("nome").asString());

        Map<String, Object> dataInvalida = pj();
        dataInvalida.put("camposPersonalizados", List.of(Map.of("campoId", data, "valor", "31/02/2026")));
        MockHttpServletResponse recusado = admin.post("/api/v1/associados", dataInvalida);
        assertThat(recusado.getStatus()).isEqualTo(400);
        assertThat(corpo(recusado)
                        .get("campos")
                        .get("camposPersonalizados." + data)
                        .asString())
                .isEqualTo("Informe uma data válida.");

        MockHttpServletResponse comTipoTrocado = admin.put(
                BASE + "/" + textoId,
                Map.of(
                        "versao",
                        texto.get("versao").asLong(),
                        "nome",
                        texto.get("nome").asString(),
                        "tipo",
                        "DATA"));
        assertThat(codigo(comTipoTrocado)).isEqualTo("CAMPO_COM_VALORES");

        // Desativado: sai do formulário, mas o valor fica e a edição não o apaga.
        JsonNode inativo = corpo(admin.post(
                BASE + "/" + textoId + "/desativacao",
                Map.of("versao", texto.get("versao").asLong())));
        JsonNode ficha = corpo(admin.get("/api/v1/associados/" + id));
        Map<String, Object> edicao = new HashMap<>();
        edicao.put("versao", ficha.get("versao").asLong());
        edicao.put("nome", ficha.get("nome").asString());
        edicao.put("camposPersonalizados", List.of(Map.of("campoId", data, "valor", "2026-03-13")));
        JsonNode editado = corpo(admin.put("/api/v1/associados/" + id, edicao));
        assertThat(valores(editado))
                .containsEntry(textoId, "Agronegócio — grãos")
                .doesNotContainKey(simNao);
        assertThat(campoNaFicha(editado, textoId).get("ativo").asBoolean()).isFalse();

        edicao.put("versao", editado.get("versao").asLong());
        edicao.put("camposPersonalizados", List.of(Map.of("campoId", textoId, "valor", "outro")));
        MockHttpServletResponse emCampoInativo = admin.put("/api/v1/associados/" + id, edicao);
        assertThat(emCampoInativo.getStatus()).isEqualTo(400);
        assertThat(corpo(emCampoInativo).get("campos").has("camposPersonalizados." + textoId))
                .isTrue();

        // Excluído: sai da ficha, e o valor continua gravado.
        admin.post(
                BASE + "/" + textoId + "/exclusao",
                Map.of("versao", inativo.get("versao").asLong()));
        assertThat(valores(corpo(admin.get("/api/v1/associados/" + id)))).doesNotContainKey(textoId);
        assertThat(jdbc.sql("select valor from associado_campo_valor where associado_id = :a and campo_id = :c")
                        .param("a", id)
                        .param("c", textoId)
                        .query(String.class)
                        .single())
                .isEqualTo("Agronegócio — grãos");
    }

    @Test
    void campoObrigatorioAtivoExigeValorNoCadastro() {
        Navegador admin = administrador();
        JsonNode campo = criarCampo(admin, "Contrato " + sufixo(), "TEXTO_CURTO", true);
        long id = campo.get("id").asLong();
        try {
            MockHttpServletResponse semValor = admin.post("/api/v1/associados", pj());
            assertThat(semValor.getStatus()).isEqualTo(400);
            assertThat(corpo(semValor)
                            .get("campos")
                            .get("camposPersonalizados." + id)
                            .asString())
                    .isEqualTo("Informe " + campo.get("nome").asString() + ".");

            Map<String, Object> comValor = pj();
            comValor.put("camposPersonalizados", List.of(Map.of("campoId", id, "valor", "CT-2026-0188")));
            assertThat(admin.post("/api/v1/associados", comValor).getStatus()).isEqualTo(201);
        } finally {
            admin.post(
                    BASE + "/" + id + "/exclusao",
                    Map.of("versao", campo.get("versao").asLong()));
        }
    }

    @Test
    void configurarCamposExigePermissaoPropria() {
        String nome = "Campo " + sufixo();
        Map<String, Object> corpo = Map.of("nome", nome, "tipo", "TEXTO_CURTO", "obrigatorio", false);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_EDITAR, Permissao.ASSOCIADOS_CADASTRAR)
                        .post(BASE, corpo)
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONFIGURAR_CAMPOS)
                        .post(BASE, corpo)
                        .getStatus())
                .isEqualTo(201);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR).get(BASE).getStatus())
                .isEqualTo(200);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR)
                        .post(BASE + "/1/desativacao", Map.of("versao", 0))
                        .getStatus())
                .isEqualTo(403);
    }

    private JsonNode criarCampo(Navegador admin, String nome, String tipo, boolean obrigatorio) {
        MockHttpServletResponse resposta =
                admin.post(BASE, Map.of("nome", nome, "tipo", tipo, "obrigatorio", obrigatorio));
        assertThat(resposta.getStatus()).isEqualTo(201);
        return corpo(resposta);
    }

    private static Map<Long, String> valores(JsonNode ficha) {
        Map<Long, String> valores = new HashMap<>();
        ficha.get("camposPersonalizados")
                .forEach(v ->
                        valores.put(v.get("campoId").asLong(), v.get("valor").asString()));
        return valores;
    }

    private static JsonNode campoNaFicha(JsonNode ficha, long campoId) {
        for (JsonNode valor : ficha.get("camposPersonalizados")) {
            if (valor.get("campoId").asLong() == campoId) {
                return valor;
            }
        }
        throw new AssertionError("Campo " + campoId + " fora da ficha");
    }

    private static List<Long> ids(JsonNode lista) {
        List<Long> ids = new ArrayList<>();
        lista.forEach(item -> ids.add(item.get("id").asLong()));
        return ids;
    }

    private static Map<String, Object> pj() {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("tipo", "PJ");
        corpo.put("documento", cnpjValido());
        corpo.put("nome", "Empresa " + UUID.randomUUID());
        return corpo;
    }

    private static String sufixo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}

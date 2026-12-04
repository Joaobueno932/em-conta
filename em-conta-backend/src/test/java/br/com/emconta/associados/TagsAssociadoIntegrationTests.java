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

/** Tags do associado ("Gerenciar Tags", NA-01, AD-01): catálogo compartilhado e as tags de cada associado. */
class TagsAssociadoIntegrationTests extends ApiIntegracao {

    @Test
    void criaTagSemDuplicarNomeComOutraCaixaOuAcento() {
        Navegador admin = administrador();
        String nome = "Agronegócio " + UUID.randomUUID().toString().substring(0, 8);

        MockHttpServletResponse criada = admin.post("/api/v1/associados/tags", Map.of("nome", "  " + nome + " "));
        assertThat(criada.getStatus()).isEqualTo(201);
        long id = corpo(criada).get("id").asLong();
        assertThat(corpo(criada).get("nome").asString()).isEqualTo(nome);

        MockHttpServletResponse repetida = admin.post(
                "/api/v1/associados/tags", Map.of("nome", nome.toUpperCase().replace("Ó", "O")));
        assertThat(repetida.getStatus()).isEqualTo(409);
        assertThat(codigo(repetida)).isEqualTo("TAG_JA_CADASTRADA");

        List<Long> ids = new ArrayList<>();
        corpo(admin.get("/api/v1/associados/tags"))
                .forEach(tag -> ids.add(tag.get("id").asLong()));
        assertThat(ids).contains(id);

        assertThat(admin.post("/api/v1/associados/tags", Map.of("nome", "x")).getStatus())
                .isEqualTo(400);
    }

    @Test
    void associadoGuardaAsTagsEHistoricoRegistraAMudanca() {
        Navegador admin = administrador();
        long alta = novaTag(admin, "Alta prioridade");
        long escritorio = novaTag(admin, "Escritório");

        Map<String, Object> novo = new HashMap<>();
        novo.put("tipo", "PJ");
        novo.put("documento", cnpjValido());
        novo.put("nome", "Empresa " + UUID.randomUUID());
        novo.put("tagIds", List.of(alta, alta));
        JsonNode criado = corpo(admin.post("/api/v1/associados", novo));
        assertThat(criado.get("tags")).hasSize(1);
        assertThat(criado.get("tags").get(0).get("id").asLong()).isEqualTo(alta);

        Map<String, Object> edicao = new HashMap<>();
        edicao.put("versao", criado.get("versao").asLong());
        edicao.put("nome", criado.get("nome").asString());
        edicao.put("tagIds", List.of(escritorio));
        JsonNode editado =
                corpo(admin.put("/api/v1/associados/" + criado.get("id").asLong(), edicao));
        assertThat(editado.get("versao").asLong())
                .isGreaterThan(criado.get("versao").asLong());
        assertThat(editado.get("tags").get(0).get("id").asLong()).isEqualTo(escritorio);

        JsonNode alteracao = corpo(
                        admin.get("/api/v1/associados/" + criado.get("id").asLong() + "/historico"))
                .get("itens")
                .get(0)
                .get("alteracoes")
                .get(0);
        assertThat(alteracao.get("campo").asString()).isEqualTo("tags");
        assertThat(alteracao.get("antes").asString()).startsWith("Alta prioridade");
        assertThat(alteracao.get("depois").asString()).startsWith("Escritório");

        Map<String, Object> inexistente = new HashMap<>(novo);
        inexistente.put("documento", cnpjValido());
        inexistente.put("tagIds", List.of(999_999_999L));
        MockHttpServletResponse recusado = admin.post("/api/v1/associados", inexistente);
        assertThat(recusado.getStatus()).isEqualTo(400);
        assertThat(corpo(recusado).get("campos").has("tagIds")).isTrue();
    }

    @Test
    void criarTagExigeCadastrarOuEditarAssociados() {
        String nome = "Tag " + UUID.randomUUID().toString().substring(0, 8);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR)
                        .post("/api/v1/associados/tags", Map.of("nome", nome))
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_EDITAR)
                        .post("/api/v1/associados/tags", Map.of("nome", nome))
                        .getStatus())
                .isEqualTo(201);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CADASTRAR)
                        .post("/api/v1/associados/tags", Map.of("nome", nome + " 2"))
                        .getStatus())
                .isEqualTo(201);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR)
                        .get("/api/v1/associados/tags")
                        .getStatus())
                .isEqualTo(200);
        assertThat(comPermissoes(Permissao.UCS_CONSULTAR)
                        .get("/api/v1/associados/tags")
                        .getStatus())
                .isEqualTo(403);
    }

    private long novaTag(Navegador admin, String prefixo) {
        MockHttpServletResponse resposta = admin.post(
                "/api/v1/associados/tags",
                Map.of("nome", prefixo + " " + UUID.randomUUID().toString().substring(0, 6)));
        assertThat(resposta.getStatus()).isEqualTo(201);
        return corpo(resposta).get("id").asLong();
    }
}

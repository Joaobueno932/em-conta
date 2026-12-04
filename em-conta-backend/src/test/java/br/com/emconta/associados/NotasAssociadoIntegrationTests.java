package br.com.emconta.associados;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import br.com.emconta.acesso.usuarios.Usuario;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Notas da linha do tempo do associado (AD-05, AD-10), com menções a usuários ativos. */
class NotasAssociadoIntegrationTests extends ApiIntegracao {

    @Test
    void registraNotaComMencoesEListaDaMaisRecenteParaAMaisAntiga() {
        Navegador admin = administrador();
        Usuario ana = criarAtivo(emailUnico("ana"));
        long id = novoAssociado(admin);

        MockHttpServletResponse primeira = admin.post(
                "/api/v1/associados/" + id + "/notas",
                Map.of(
                        "texto",
                        "  Conferir o contrato social\r\n\r\n\r\n\r\nantes do aditivo.  ",
                        "mencoes",
                        List.of(ana.getId(), ana.getId())));
        assertThat(primeira.getStatus()).isEqualTo(201);
        JsonNode nota = corpo(primeira);
        assertThat(nota.get("texto").asString()).isEqualTo("Conferir o contrato social\n\nantes do aditivo.");
        assertThat(nota.get("mencoes")).hasSize(1);
        assertThat(nota.get("mencoes").get(0).get("nome").asString()).isEqualTo(ana.getNome());
        assertThat(nota.get("autor").get("nome").asString()).startsWith("Pessoa ");

        admin.post("/api/v1/associados/" + id + "/notas", Map.of("texto", "Segunda nota"));

        JsonNode pagina = corpo(admin.get("/api/v1/associados/" + id + "/notas"));
        assertThat(pagina.get("totalItens").asLong()).isEqualTo(2);
        assertThat(pagina.get("itens").get(0).get("texto").asString()).isEqualTo("Segunda nota");
        assertThat(pagina.get("itens").get(1).get("mencoes")).hasSize(1);
        assertThat(corpo(admin.get("/api/v1/associados/" + id + "/notas?tamanho=1&pagina=1"))
                        .get("itens")
                        .get(0)
                        .get("id")
                        .asLong())
                .isEqualTo(nota.get("id").asLong());
    }

    @Test
    void recusaNotaVaziaLongaOuComMencaoInvalidaEAssociadoInexistente() {
        Navegador admin = administrador();
        long id = novoAssociado(admin);
        String url = "/api/v1/associados/" + id + "/notas";

        MockHttpServletResponse vazia = admin.post(url, Map.of("texto", " \n "));
        assertThat(vazia.getStatus()).isEqualTo(400);
        assertThat(corpo(vazia).get("campos").get("texto").asString()).isEqualTo("Escreva a nota.");

        assertThat(corpo(admin.post(url, Map.of("texto", "x".repeat(2001))))
                        .get("campos")
                        .has("texto"))
                .isTrue();

        MockHttpServletResponse mencaoInvalida =
                admin.post(url, Map.of("texto", "Olá", "mencoes", List.of(999_999_999L)));
        assertThat(corpo(mencaoInvalida).get("campos").get("mencoes").asString())
                .isEqualTo("Mencione só usuários ativos da equipe.");

        assertThat(admin.post("/api/v1/associados/999999999/notas", Map.of("texto", "Olá"))
                        .getStatus())
                .isEqualTo(404);
        assertThat(admin.get("/api/v1/associados/999999999/notas").getStatus()).isEqualTo(404);
    }

    @Test
    void anotarELerExigemPermissoesProprias() {
        long id = novoAssociado(administrador());
        String url = "/api/v1/associados/" + id + "/notas";

        Navegador leitor = comPermissoes(Permissao.ASSOCIADOS_CONSULTAR_HISTORICO);
        assertThat(leitor.get(url).getStatus()).isEqualTo(200);
        assertThat(leitor.post(url, Map.of("texto", "Olá")).getStatus()).isEqualTo(403);

        Navegador editor = comPermissoes(Permissao.ASSOCIADOS_EDITAR);
        assertThat(editor.post(url, Map.of("texto", "Olá")).getStatus()).isEqualTo(403);
        assertThat(editor.get(url).getStatus()).isEqualTo(403);

        assertThat(comPermissoes(Permissao.ASSOCIADOS_ANOTAR)
                        .post(url, Map.of("texto", "Olá"))
                        .getStatus())
                .isEqualTo(201);
    }

    private long novoAssociado(Navegador admin) {
        MockHttpServletResponse resposta = admin.post(
                "/api/v1/associados",
                Map.of("tipo", "PJ", "documento", cnpjValido(), "nome", "Empresa " + UUID.randomUUID()));
        assertThat(resposta.getStatus()).isEqualTo(201);
        return corpo(resposta).get("id").asLong();
    }
}

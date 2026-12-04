package br.com.emconta.associados;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Histórico de alterações entre associados (HA-01 a HA-08, DT-01 a DT-11). */
class HistoricoGeralIntegrationTests extends ApiIntegracao {

    @Test
    void listaAlteracoesDeVariosAssociadosComBuscaFiltrosEOrdem() {
        Navegador admin = administrador();
        String marca = UUID.randomUUID().toString().substring(0, 8);
        long primeiro = novoAssociado(admin, "Alfa " + marca);
        long segundo = novoAssociado(admin, "Beta " + marca);
        JsonNode ficha = corpo(admin.get("/api/v1/associados/" + segundo));
        admin.put(
                "/api/v1/associados/" + segundo,
                Map.of("versao", ficha.get("versao").asLong(), "nome", "Beta renomeada " + marca));
        admin.post("/api/v1/associados/" + primeiro + "/contatos", Map.of("nome", "Contato", "email", "c@x.com.br"));

        JsonNode pagina = corpo(admin.get("/api/v1/historico?busca=" + marca + "&tamanho=10"));
        assertThat(pagina.get("totalItens").asLong()).isEqualTo(4);
        JsonNode recente = pagina.get("itens").get(0);
        assertThat(recente.get("acao").asString()).isEqualTo("CONTATO_ADICIONADO");
        assertThat(recente.get("categoria").asString()).isEqualTo("CONTATOS");
        assertThat(recente.get("associado").get("id").asLong()).isEqualTo(primeiro);
        assertThat(recente.get("associado").get("tipo").asString()).isEqualTo("PJ");
        assertThat(recente.get("evento").asString()).matches("EVT-\\d{6,}");
        assertThat(recente.get("autor").get("nome").asString()).startsWith("Pessoa ");

        JsonNode antigos = corpo(admin.get("/api/v1/historico?busca=" + marca + "&ordem=ANTIGOS"));
        assertThat(antigos.get("itens").get(0).get("acao").asString()).isEqualTo("ASSOCIADO_CADASTRADO");

        JsonNode cadastro = corpo(admin.get("/api/v1/historico?busca=" + marca + "&categoria=CADASTRO"));
        assertThat(cadastro.get("totalItens").asLong()).isEqualTo(3);

        JsonNode criacoes = corpo(
                admin.get("/api/v1/historico?busca=" + marca + "&acao=ASSOCIADO_CADASTRADO&acao=CONTATO_ADICIONADO"));
        assertThat(criacoes.get("totalItens").asLong()).isEqualTo(3);

        JsonNode doSegundo = corpo(admin.get("/api/v1/historico?associadoId=" + segundo));
        List<String> acoes = new ArrayList<>();
        doSegundo.get("itens").forEach(r -> acoes.add(r.get("acao").asString()));
        assertThat(acoes).containsExactly("ASSOCIADO_ALTERADO", "ASSOCIADO_CADASTRADO");
        JsonNode alteracao = doSegundo.get("itens").get(0).get("alteracoes").get(0);
        assertThat(alteracao.get("campo").asString()).isEqualTo("nome");
        assertThat(alteracao.get("depois").asString()).isEqualTo("Beta renomeada " + marca);

        Instant agora = Instant.now();
        assertThat(corpo(admin.get("/api/v1/historico?busca=" + marca + "&desde=" + agora.plus(1, ChronoUnit.HOURS)))
                        .get("totalItens")
                        .asLong())
                .isZero();
        assertThat(corpo(admin.get("/api/v1/historico?busca=" + marca + "&desde=" + agora.minus(1, ChronoUnit.HOURS)
                                + "&ate=" + agora.plus(1, ChronoUnit.HOURS)))
                        .get("totalItens")
                        .asLong())
                .isEqualTo(4);
    }

    @Test
    void detalheDoRegistroEPermissao() {
        Navegador admin = administrador();
        String marca = UUID.randomUUID().toString().substring(0, 8);
        long id = novoAssociado(admin, "Gama " + marca);
        long registroId = corpo(admin.get("/api/v1/historico?associadoId=" + id))
                .get("itens")
                .get(0)
                .get("id")
                .asLong();

        JsonNode registro = corpo(admin.get("/api/v1/historico/" + registroId));
        assertThat(registro.get("acao").asString()).isEqualTo("ASSOCIADO_CADASTRADO");
        assertThat(registro.get("associado").get("nome").asString()).isEqualTo("Gama " + marca);
        assertThat(admin.get("/api/v1/historico/999999999").getStatus()).isEqualTo(404);

        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR)
                        .get("/api/v1/historico")
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR_HISTORICO)
                        .get("/api/v1/historico/" + registroId)
                        .getStatus())
                .isEqualTo(200);
        assertThat(admin.get("/api/v1/historico?tamanho=101").getStatus()).isEqualTo(400);
    }

    private long novoAssociado(Navegador admin, String nome) {
        MockHttpServletResponse resposta =
                admin.post("/api/v1/associados", Map.of("tipo", "PJ", "documento", cnpjValido(), "nome", nome));
        assertThat(resposta.getStatus()).isEqualTo(201);
        return corpo(resposta).get("id").asLong();
    }
}

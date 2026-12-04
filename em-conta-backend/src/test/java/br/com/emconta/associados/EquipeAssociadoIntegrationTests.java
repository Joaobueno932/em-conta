package br.com.emconta.associados;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.acesso.usuarios.Permissao;
import br.com.emconta.acesso.usuarios.Usuario;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Equipe Em Conta do associado (NA-01, AD-01, "Selecionar Responsáveis" e "Compartilhar com"). */
class EquipeAssociadoIntegrationTests extends ApiIntegracao {

    @Test
    void equipeListaSoUsuariosAtivosSemEmailEExigePermissao() {
        Navegador admin = administrador();
        Usuario ativo = criarAtivo(emailUnico("equipe"), Perfil.ADMINISTRADOR);
        Usuario desativado = criarAtivo(emailUnico("saiu"));
        desativar(desativado.getId());

        MockHttpServletResponse resposta = admin.get("/api/v1/equipe");
        assertThat(resposta.getStatus()).isEqualTo(200);
        List<Long> ids = new ArrayList<>();
        corpo(resposta).forEach(membro -> ids.add(membro.get("id").asLong()));
        assertThat(ids).contains(ativo.getId()).doesNotContain(desativado.getId());
        JsonNode membro = membroDe(corpo(resposta), ativo.getId());
        assertThat(membro.get("nome").asString()).isEqualTo(ativo.getNome());
        assertThat(membro.get("perfis").get(0).asString()).isEqualTo("Administrador");
        assertThat(membro.has("email")).isFalse();

        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR)
                        .get("/api/v1/equipe")
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.EQUIPE_CONSULTAR)
                        .get("/api/v1/equipe")
                        .getStatus())
                .isEqualTo(200);
        assertThat(new Navegador(mvc, json).get("/api/v1/equipe").getStatus()).isEqualTo(401);
    }

    @Test
    void cadastroGravaVendedorResponsaveisECompartilhamentoEListagemFiltraPorResponsavel() {
        Navegador admin = administrador();
        Usuario ana = criarAtivo(emailUnico("ana"));
        Usuario bruno = criarAtivo(emailUnico("bruno"));
        Usuario carla = criarAtivo(emailUnico("carla"));
        String nome = "Equipe " + UUID.randomUUID();

        Map<String, Object> corpo = pj(nome);
        corpo.put("vendedorId", ana.getId());
        corpo.put("responsaveisIds", List.of(carla.getId(), bruno.getId(), carla.getId()));
        corpo.put("compartilhadoComIds", List.of(ana.getId()));
        MockHttpServletResponse criado = admin.post("/api/v1/associados", corpo);
        assertThat(criado.getStatus()).isEqualTo(201);
        long id = corpo(criado).get("id").asLong();

        JsonNode ficha = corpo(admin.get("/api/v1/associados/" + id));
        assertThat(ficha.get("vendedor").get("id").asLong()).isEqualTo(ana.getId());
        assertThat(ficha.get("vendedor").get("nome").asString()).isEqualTo(ana.getNome());
        assertThat(ficha.get("responsaveis")).hasSize(2);
        assertThat(ficha.get("compartilhadoCom").get(0).get("id").asLong()).isEqualTo(ana.getId());

        JsonNode pagina = corpo(admin.get("/api/v1/associados?responsavelId=" + bruno.getId()));
        assertThat(pagina.get("totalItens").asLong()).isEqualTo(1);
        JsonNode linha = pagina.get("itens").get(0);
        assertThat(linha.get("id").asLong()).isEqualTo(id);
        assertThat(linha.get("responsaveis")).hasSize(2);
        assertThat(corpo(admin.get("/api/v1/associados?responsavelId=" + ana.getId()))
                        .get("totalItens")
                        .asLong())
                .as("vendedor e compartilhamento não contam como responsável")
                .isZero();

        JsonNode registro = corpo(admin.get("/api/v1/associados/" + id + "/historico"))
                .get("itens")
                .get(0);
        assertThat(registro.toString()).contains("vendedor", "responsaveis", ana.getNome());
    }

    @Test
    void recusaUsuarioInexistenteOuDesativadoMasMantemQuemJaEstavaNaEquipe() {
        Navegador admin = administrador();
        Usuario responsavel = criarAtivo(emailUnico("resp"));
        Usuario desativado = criarAtivo(emailUnico("inativo"));
        desativar(desativado.getId());

        Map<String, Object> inexistente = pj("Empresa " + UUID.randomUUID());
        inexistente.put("responsaveisIds", List.of(999_999_999L));
        MockHttpServletResponse semUsuario = admin.post("/api/v1/associados", inexistente);
        assertThat(semUsuario.getStatus()).isEqualTo(400);
        assertThat(corpo(semUsuario).get("campos").get("responsaveisIds").asString())
                .isEqualTo("Selecione usuários ativos da equipe.");

        Map<String, Object> comInativo = pj("Empresa " + UUID.randomUUID());
        comInativo.put("vendedorId", desativado.getId());
        assertThat(corpo(admin.post("/api/v1/associados", comInativo))
                        .get("campos")
                        .has("vendedorId"))
                .isTrue();

        Map<String, Object> novo = pj("Empresa " + UUID.randomUUID());
        novo.put("responsaveisIds", List.of(responsavel.getId()));
        JsonNode criado = corpo(admin.post("/api/v1/associados", novo));
        desativar(responsavel.getId());

        Map<String, Object> edicao = new HashMap<>();
        edicao.put("versao", criado.get("versao").asLong());
        edicao.put("nome", "Outro nome");
        edicao.put("responsaveisIds", List.of(responsavel.getId()));
        MockHttpServletResponse editado =
                admin.put("/api/v1/associados/" + criado.get("id").asLong(), edicao);
        assertThat(editado.getStatus())
                .as("quem já era responsável continua aceito")
                .isEqualTo(200);
        assertThat(corpo(editado).get("responsaveis").get(0).get("id").asLong()).isEqualTo(responsavel.getId());
    }

    @Test
    void mudarSoAEquipeGeraNovaVersaoERegistraNoHistorico() {
        Navegador admin = administrador();
        Usuario ana = criarAtivo(emailUnico("ana"));
        JsonNode criado = corpo(admin.post("/api/v1/associados", pj("Empresa " + UUID.randomUUID())));
        long id = criado.get("id").asLong();
        long versao = criado.get("versao").asLong();

        Map<String, Object> edicao = new HashMap<>();
        edicao.put("versao", versao);
        edicao.put("nome", criado.get("nome").asString());
        edicao.put("compartilhadoComIds", List.of(ana.getId()));
        JsonNode editado = corpo(admin.put("/api/v1/associados/" + id, edicao));
        assertThat(editado.get("versao").asLong()).isGreaterThan(versao);
        assertThat(editado.get("compartilhadoCom").get(0).get("nome").asString())
                .isEqualTo(ana.getNome());

        JsonNode registro = corpo(admin.get("/api/v1/associados/" + id + "/historico"))
                .get("itens")
                .get(0);
        assertThat(registro.get("acao").asString()).isEqualTo("ASSOCIADO_ALTERADO");
        assertThat(registro.get("alteracoes")).hasSize(1);
        JsonNode alteracao = registro.get("alteracoes").get(0);
        assertThat(alteracao.get("campo").asString()).isEqualTo("compartilhadoCom");
        assertThat(alteracao.get("depois").asString()).isEqualTo(ana.getNome());

        // A versão antiga não sobrescreve.
        assertThat(admin.put("/api/v1/associados/" + id, edicao).getStatus()).isEqualTo(409);
    }

    private void desativar(long usuarioId) {
        jdbc.sql("update usuario set situacao = 'DESATIVADO' where id = :id")
                .param("id", usuarioId)
                .update();
    }

    private static JsonNode membroDe(JsonNode lista, long id) {
        for (JsonNode membro : lista) {
            if (membro.get("id").asLong() == id) {
                return membro;
            }
        }
        throw new AssertionError("Usuário " + id + " fora da equipe");
    }

    private static Map<String, Object> pj(String nome) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("tipo", "PJ");
        corpo.put("documento", cnpjValido());
        corpo.put("nome", nome);
        return corpo;
    }
}

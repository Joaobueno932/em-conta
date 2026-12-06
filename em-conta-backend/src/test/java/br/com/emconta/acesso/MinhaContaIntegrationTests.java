package br.com.emconta.acesso;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ArmazenamentoIntegracao;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

/** Minha conta: telefone, foto no MinIO e tema, com MySQL e MinIO reais. */
class MinhaContaIntegrationTests extends ArmazenamentoIntegracao {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};

    @Test
    void qualquerUsuarioAlteraOProprioTelefoneSemPermissaoDeUsuarios() {
        String email = emailUnico("conta");
        criarAtivo(email);
        Navegador eu = logado(email);

        assertThat(corpo(eu.get("/api/v1/usuarios/eu")).get("email").asString()).isEqualTo(email);
        assertThat(eu.patch("/api/v1/usuarios/eu", Map.of("telefone", "(67) 99999-0000"))
                        .getStatus())
                .isEqualTo(200);
        assertThat(corpo(eu.get("/api/v1/usuarios/eu")).get("telefone").asString())
                .isEqualTo("67999990000");
        MockHttpServletResponse invalido = eu.patch("/api/v1/usuarios/eu", Map.of("telefone", "123"));
        assertThat(invalido.getStatus()).isEqualTo(400);
        assertThat(corpo(invalido).get("campos").has("telefone")).isTrue();
        Map<String, Object> vazio = new HashMap<>();
        vazio.put("telefone", null);
        assertThat(corpo(eu.patch("/api/v1/usuarios/eu", vazio)).get("telefone").isNull())
                .isTrue();
        // Continua sem acesso à administração de usuários.
        assertThat(eu.get("/api/v1/usuarios").getStatus()).isEqualTo(403);
        assertThat(new Navegador(mvc, json).get("/api/v1/usuarios/eu").getStatus())
                .isEqualTo(401);
    }

    @Test
    void fotoVaiParaOArmazenamentoETrocaApagaAAnterior() throws Exception {
        String email = emailUnico("foto");
        long id = criarAtivo(email).getId();
        Navegador eu = logado(email);

        assertThat(eu.get("/api/v1/usuarios/eu/foto").getStatus()).isEqualTo(404);
        MockHttpServletResponse enviada = eu.multipartPut("/api/v1/usuarios/eu/foto", arquivo("eu.png", PNG));
        assertThat(enviada.getStatus()).isEqualTo(200);
        assertThat(corpo(enviada).get("temFoto").asBoolean()).isTrue();
        String primeira = chave(id);
        assertThat(primeira).startsWith("usuarios/" + id + "/");

        MockHttpServletResponse foto = eu.get("/api/v1/usuarios/eu/foto");
        assertThat(foto.getStatus()).isEqualTo(200);
        assertThat(foto.getContentType()).isEqualTo("image/png");
        assertThat(foto.getContentAsByteArray()).isEqualTo(PNG);

        assertThat(eu.multipartPut("/api/v1/usuarios/eu/foto", arquivo("eu.jpg", JPG))
                        .getStatus())
                .isEqualTo(200);
        assertThat(chave(id)).isNotEqualTo(primeira);
        assertThat(eu.get("/api/v1/usuarios/eu/foto").getContentType()).isEqualTo("image/jpeg");

        MockHttpServletResponse texto =
                eu.multipartPut("/api/v1/usuarios/eu/foto", arquivo("eu.png", "não é imagem".getBytes()));
        assertThat(texto.getStatus()).isEqualTo(400);
        assertThat(eu.multipartPut("/api/v1/usuarios/eu/foto", arquivo("grande.png", grande()))
                        .getStatus())
                .isEqualTo(413);

        assertThat(eu.delete("/api/v1/usuarios/eu/foto").getStatus()).isEqualTo(204);
        assertThat(chave(id)).isNull();
        assertThat(eu.get("/api/v1/usuarios/eu/foto").getStatus()).isEqualTo(404);
    }

    @Test
    void temaFicaGuardadoPorUsuario() {
        String email = emailUnico("tema");
        criarAtivo(email);
        Navegador eu = logado(email);

        assertThat(corpo(eu.get("/api/v1/usuarios/eu/preferencias")).get("tema").isNull())
                .isTrue();
        assertThat(corpo(eu.put("/api/v1/usuarios/eu/preferencias", Map.of("tema", "ESCURO")))
                        .get("tema")
                        .asString())
                .isEqualTo("ESCURO");
        assertThat(corpo(eu.put("/api/v1/usuarios/eu/preferencias", Map.of("tema", "SISTEMA")))
                        .get("tema")
                        .asString())
                .isEqualTo("SISTEMA");
        assertThat(corpo(eu.get("/api/v1/usuarios/eu/preferencias")).get("tema").asString())
                .isEqualTo("SISTEMA");
        assertThat(eu.put("/api/v1/usuarios/eu/preferencias", Map.of("tema", "ROXO"))
                        .getStatus())
                .isEqualTo(400);

        // Cada usuário tem o seu.
        String outro = emailUnico("tema-outro");
        criarAtivo(outro);
        assertThat(corpo(logado(outro).get("/api/v1/usuarios/eu/preferencias"))
                        .get("tema")
                        .isNull())
                .isTrue();
    }

    private String chave(long id) {
        return jdbc.sql("select foto_chave from usuario where id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    private static MockMultipartFile arquivo(String nome, byte[] conteudo) {
        return new MockMultipartFile("arquivo", nome, "application/octet-stream", conteudo);
    }

    private static byte[] grande() {
        byte[] conteudo = new byte[2 * 1024 * 1024 + 10];
        System.arraycopy(PNG, 0, conteudo, 0, PNG.length);
        return conteudo;
    }
}

package br.com.emconta.associados;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ArmazenamentoIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/** Documentos do associado (AT-11/12, NC-04, RV-D, anexos de AD-01), com MySQL e MinIO reais. */
class DocumentosAssociadoIntegrationTests extends ArmazenamentoIntegracao {

    private static final byte[] PDF =
            "%PDF-1.4\n%teste\n1 0 obj\n<<>>\nendobj\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};

    @Test
    void enviaListaBaixaERemoveLogicamenteComHistorico() throws Exception {
        Navegador admin = administrador();
        long id = novoAssociado(admin);
        String base = "/api/v1/associados/" + id + "/documentos";

        MockHttpServletResponse enviado = admin.multipart(
                base,
                arquivo("../identidade do representante.pdf", PDF),
                Map.of("tipo", "IDENTIFICACAO", "descricao", " do representante "));
        assertThat(enviado.getStatus()).isEqualTo(201);
        JsonNode documento = corpo(enviado);
        long documentoId = documento.get("id").asLong();
        assertThat(documento.get("tipo").asString()).isEqualTo("IDENTIFICACAO");
        assertThat(documento.get("tipoRotulo").asString()).isEqualTo("Documento de identificação com foto");
        assertThat(documento.get("descricao").asString()).isEqualTo("do representante");
        assertThat(documento.get("nomeArquivo").asString()).isEqualTo("identidade do representante.pdf");
        assertThat(documento.get("formato").asString()).isEqualTo("PDF");
        assertThat(documento.get("tamanho").asLong()).isEqualTo(PDF.length);
        assertThat(documento.get("enviadoPor").get("nome").asString()).startsWith("Pessoa ");

        assertThat(ids(corpo(admin.get(base)))).containsExactly(documentoId);

        MockHttpServletResponse conteudo = admin.get(base + "/" + documentoId + "/conteudo");
        assertThat(conteudo.getStatus()).isEqualTo(200);
        assertThat(conteudo.getContentType()).isEqualTo("application/pdf");
        assertThat(conteudo.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(conteudo.getHeader("Content-Disposition")).startsWith("inline");
        assertThat(conteudo.getContentAsByteArray()).isEqualTo(PDF);

        MockHttpServletResponse obsoleta = admin.post(base + "/" + documentoId + "/remocao", Map.of("versao", 9));
        assertThat(obsoleta.getStatus()).isEqualTo(409);
        assertThat(admin.post(
                                base + "/" + documentoId + "/remocao",
                                Map.of("versao", documento.get("versao").asLong()))
                        .getStatus())
                .isEqualTo(204);
        assertThat(ids(corpo(admin.get(base)))).isEmpty();
        assertThat(admin.get(base + "/" + documentoId + "/conteudo").getStatus())
                .isEqualTo(404);
        assertThat(jdbc.sql("select count(*) from associado_documento where id = :id and removido_em is not null")
                        .param("id", documentoId)
                        .query(Long.class)
                        .single())
                .as("remoção lógica")
                .isEqualTo(1);

        JsonNode historico = corpo(admin.get("/api/v1/associados/" + id + "/historico?categoria=DOCUMENTOS"))
                .get("itens");
        List<String> acoes = new ArrayList<>();
        historico.forEach(r -> acoes.add(r.get("acao").asString()));
        assertThat(acoes).containsExactly("DOCUMENTO_REMOVIDO", "DOCUMENTO_ENVIADO");
        assertThat(historico.toString()).doesNotContain("identidade do representante");
    }

    @Test
    void aceitaPngEJpgEVinculaAUcSoNosTiposDaUc() {
        Navegador admin = administrador();
        long[] associadoEUc = associadoComUc(admin);
        long id = associadoEUc[0];
        long ucId = associadoEUc[1];
        String base = "/api/v1/associados/" + id + "/documentos";

        JsonNode conta = corpo(admin.multipart(
                base, arquivo("conta.png", PNG), Map.of("tipo", "CONTA_ENERGIA", "ucId", String.valueOf(ucId))));
        assertThat(conta.get("formato").asString()).isEqualTo("PNG");
        assertThat(conta.get("ucId").asLong()).isEqualTo(ucId);
        assertThat(conta.get("ucNumero").asString()).isNotBlank();

        JsonNode foto = corpo(admin.multipart(base, arquivo("rg.JPEG", JPG), Map.of("tipo", "IDENTIFICACAO")));
        assertThat(foto.get("formato").asString()).isEqualTo("JPG");

        MockHttpServletResponse ucEmTipoErrado = admin.multipart(
                base, arquivo("rg.pdf", PDF), Map.of("tipo", "IDENTIFICACAO", "ucId", String.valueOf(ucId)));
        assertThat(ucEmTipoErrado.getStatus()).isEqualTo(400);
        assertThat(corpo(ucEmTipoErrado).get("campos").has("ucId")).isTrue();

        long outra = associadoComUc(admin)[1];
        MockHttpServletResponse ucDeOutro = admin.multipart(
                base, arquivo("conta.pdf", PDF), Map.of("tipo", "CONTA_ENERGIA", "ucId", String.valueOf(outra)));
        assertThat(ucDeOutro.getStatus()).isEqualTo(404);
        assertThat(codigo(ucDeOutro)).isEqualTo("UC_NAO_ENCONTRADA");
    }

    @Test
    void recusaFormatoExtensaoVazioTamanhoETipo() {
        Navegador admin = administrador();
        String base = "/api/v1/associados/" + novoAssociado(admin) + "/documentos";

        Map<String, MockHttpServletResponse> casos = new HashMap<>();
        casos.put("PNG com extensão .pdf", admin.multipart(base, arquivo("x.pdf", PNG), Map.of("tipo", "OUTRO")));
        casos.put("executável", admin.multipart(base, arquivo("x.exe", "MZ".getBytes()), Map.of("tipo", "OUTRO")));
        casos.put("vazio", admin.multipart(base, arquivo("x.pdf", new byte[0]), Map.of("tipo", "OUTRO")));
        casos.forEach((caso, resposta) -> {
            assertThat(resposta.getStatus()).as(caso).isEqualTo(400);
            assertThat(codigo(resposta)).as(caso).isEqualTo("ARQUIVO_INVALIDO");
            assertThat(corpo(resposta).get("campos").has("arquivo")).as(caso).isTrue();
        });

        byte[] grande = Arrays.copyOf(PDF, 10 * 1024 * 1024 + 1);
        MockHttpServletResponse muitoGrande = admin.multipart(base, arquivo("x.pdf", grande), Map.of("tipo", "OUTRO"));
        assertThat(muitoGrande.getStatus()).isEqualTo(413);
        assertThat(codigo(muitoGrande)).isEqualTo("ARQUIVO_MUITO_GRANDE");

        MockHttpServletResponse semTipo = admin.multipart(base, arquivo("x.pdf", PDF), Map.of());
        assertThat(semTipo.getStatus()).isEqualTo(400);
        MockHttpServletResponse tipoInvalido = admin.multipart(base, arquivo("x.pdf", PDF), Map.of("tipo", "SELFIE"));
        assertThat(corpo(tipoInvalido).get("campos").get("tipo").asString()).isEqualTo("Tipo de documento inválido.");

        assertThat(ids(corpo(admin.get(base)))).as("nada foi registrado").isEmpty();
    }

    @Test
    void consultarEEnviarExigemPermissoesProprias() {
        Navegador admin = administrador();
        long id = novoAssociado(admin);
        String base = "/api/v1/associados/" + id + "/documentos";
        long documentoId = corpo(admin.multipart(base, arquivo("x.pdf", PDF), Map.of("tipo", "OUTRO")))
                .get("id")
                .asLong();

        Navegador leitor = comPermissoes(Permissao.ASSOCIADOS_CONSULTAR_DOCUMENTOS);
        assertThat(leitor.get(base).getStatus()).isEqualTo(200);
        assertThat(leitor.get(base + "/" + documentoId + "/conteudo").getStatus())
                .isEqualTo(200);
        assertThat(leitor.multipart(base, arquivo("x.pdf", PDF), Map.of("tipo", "OUTRO"))
                        .getStatus())
                .isEqualTo(403);
        assertThat(leitor.post(base + "/" + documentoId + "/remocao", Map.of("versao", 0))
                        .getStatus())
                .isEqualTo(403);

        Navegador editor = comPermissoes(Permissao.ASSOCIADOS_EDITAR, Permissao.ASSOCIADOS_CONSULTAR);
        assertThat(editor.get(base).getStatus()).isEqualTo(403);

        Navegador remetente = comPermissoes(Permissao.ASSOCIADOS_ENVIAR_DOCUMENTOS);
        assertThat(remetente
                        .multipart(base, arquivo("y.pdf", PDF), Map.of("tipo", "OUTRO"))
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

    private static MockMultipartFile arquivo(String nome, byte[] conteudo) {
        return new MockMultipartFile("arquivo", nome, "application/octet-stream", conteudo);
    }

    private static List<Long> ids(JsonNode lista) {
        List<Long> ids = new ArrayList<>();
        lista.forEach(item -> ids.add(item.get("id").asLong()));
        return ids;
    }
}

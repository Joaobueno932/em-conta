package br.com.emconta.documentos;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Modelos de documento: versões, disponibilização, catálogo de campos e prévia em PDF, sobre MySQL real. */
class ModelosDocumentoIntegrationTests extends ApiIntegracao {

    @Test
    void criaEditaDisponibilizaEPreservaAVersaoAnterior() {
        Navegador admin = administrador();
        String nome = "Termo de Adesão " + marca();

        MockHttpServletResponse criado =
                admin.post("/api/v1/documentos/modelos", Map.of("nome", nome, "tipo", "ADESAO"));
        assertThat(criado.getStatus()).isEqualTo(201);
        JsonNode m = corpo(criado);
        long id = m.get("modelo").get("id").asLong();
        assertThat(m.get("modelo").get("versaoRascunho").asInt()).isEqualTo(1);
        assertThat(m.get("modelo").get("versaoDisponivel").isNull()).isTrue();
        assertThat(codigo(
                        admin.post("/api/v1/documentos/modelos", Map.of("nome", nome.toUpperCase(), "tipo", "ADESAO"))))
                .isEqualTo("MODELO_JA_CADASTRADO");

        // Rascunho vazio não é disponibilizado.
        long versaoRascunho = rascunho(m).get("versao").asLong();
        assertThat(codigo(admin.post(
                        "/api/v1/documentos/modelos/" + id + "/disponibilizacao", Map.of("versao", versaoRascunho))))
                .isEqualTo("MODELO_VAZIO");

        // Campo desconhecido é aceito no rascunho, mas barra a disponibilização.
        JsonNode salvo = corpo(admin.put(
                "/api/v1/documentos/modelos/" + id + "/rascunho",
                Map.of(
                        "versao",
                        versaoRascunho,
                        "blocos",
                        List.of(
                                Map.of("tipo", "TITULO", "texto", "1. PARTES"),
                                Map.of(
                                        "tipo",
                                        "PARAGRAFO",
                                        "texto",
                                        "Pelo presente, {{nome}}, CPF {{documento}} {{inventado}}."),
                                Map.of("tipo", "UCS", "colunas", List.of("uc_numero", "uc_consumo"))))));
        JsonNode r = rascunho(salvo);
        assertThat(r.get("camposNaoReconhecidos")).hasSize(1);
        assertThat(r.get("camposNaoReconhecidos").get(0).asString()).isEqualTo("inventado");
        MockHttpServletResponse barrado = admin.post(
                "/api/v1/documentos/modelos/" + id + "/disponibilizacao",
                Map.of("versao", r.get("versao").asLong()));
        assertThat(barrado.getStatus()).isEqualTo(422);
        assertThat(codigo(barrado)).isEqualTo("CAMPOS_NAO_RECONHECIDOS");
        assertThat(corpo(barrado).get("campos").get(0).asString()).isEqualTo("inventado");

        // Versão antiga do rascunho não sobrescreve.
        assertThat(codigo(admin.put(
                        "/api/v1/documentos/modelos/" + id + "/rascunho",
                        Map.of(
                                "versao",
                                versaoRascunho,
                                "blocos",
                                List.of(Map.of("tipo", "PARAGRAFO", "texto", "x"))))))
                .isEqualTo("CONFLITO_CONCORRENTE");

        JsonNode corrigido = corpo(admin.put(
                "/api/v1/documentos/modelos/" + id + "/rascunho",
                Map.of(
                        "versao",
                        r.get("versao").asLong(),
                        "blocos",
                        List.of(Map.of("tipo", "PARAGRAFO", "texto", "Pelo presente, {{nome}}, CPF {{documento}}.")))));
        JsonNode v1 = corpo(admin.post(
                "/api/v1/documentos/modelos/" + id + "/disponibilizacao",
                Map.of("versao", rascunho(corrigido).get("versao").asLong(), "nota", "Primeira versão")));
        assertThat(v1.get("modelo").get("versaoDisponivel").asInt()).isEqualTo(1);
        assertThat(v1.get("modelo").get("versaoRascunho").isNull()).isTrue();

        // Editar a disponível abre o rascunho v2 a partir dela; disponibilizar guarda a v1 como anterior.
        JsonNode aberto = corpo(admin.post("/api/v1/documentos/modelos/" + id + "/rascunho", null));
        assertThat(aberto.get("modelo").get("versaoRascunho").asInt()).isEqualTo(2);
        assertThat(rascunho(aberto).get("blocos").get(0).get("texto").asString())
                .contains("{{nome}}");
        JsonNode v2 = corpo(admin.post(
                "/api/v1/documentos/modelos/" + id + "/disponibilizacao",
                Map.of("versao", rascunho(aberto).get("versao").asLong())));
        assertThat(v2.get("modelo").get("versaoDisponivel").asInt()).isEqualTo(2);
        JsonNode versoes = v2.get("versoes");
        assertThat(versoes.get(1).get("numero").asInt()).isEqualTo(1);
        assertThat(versoes.get(1).get("situacao").asString()).isEqualTo("ANTERIOR");
        assertThat(versoes.get(1).get("nota").asString()).isEqualTo("Primeira versão");

        JsonNode lista =
                corpo(admin.get("/api/v1/documentos/modelos?situacao=DISPONIVEL&busca=" + nome.substring(0, 20)));
        assertThat(lista.get("totalItens").asLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void previaGeraPdfComDadosDeExemploETextoEscapado() throws Exception {
        Navegador admin = administrador();
        MockHttpServletResponse resposta = admin.post(
                "/api/v1/documentos/previa",
                Map.of(
                        "titulo",
                        "Termo <b>teste</b>",
                        "blocos",
                        List.of(
                                Map.of(
                                        "tipo",
                                        "PARAGRAFO",
                                        "texto",
                                        "Contratante: {{nome}} <script>x</script> {{outro}}"),
                                Map.of("tipo", "UCS", "colunas", List.of("uc_numero", "desconto")))));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(resposta.getContentType()).isEqualTo("application/pdf");
        byte[] pdf = resposta.getContentAsByteArray();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        try (PDDocument documento = Loader.loadPDF(new ByteArrayInputStream(pdf).readAllBytes())) {
            String texto = new PDFTextStripper().getText(documento);
            assertThat(texto)
                    .contains("Larissa Moreira Santos", "6***8840", "15%", "Termo <b>teste</b>", "<script>x</script>");
            assertThat(texto).contains("[campo não reconhecido: outro]");
        }

        assertThat(codigo(admin.post(
                        "/api/v1/documentos/previa",
                        Map.of("titulo", "x", "blocos", List.of(Map.of("tipo", "UCS", "colunas", List.of("nome")))))))
                .isEqualTo("DADOS_INVALIDOS");
    }

    @Test
    void catalogoEPermissoes() {
        JsonNode campos = corpo(administrador().get("/api/v1/documentos/campos"));
        assertThat(campos.size()).isEqualTo(CampoDocumento.values().length);
        assertThat(campos.get(0).get("chave").asString()).isEqualTo("nome");

        assertThat(new Navegador(mvc, json).get("/api/v1/documentos/modelos").getStatus())
                .isEqualTo(401);
        Navegador consulta = comPermissoes(Permissao.DOCUMENTOS_CONSULTAR);
        assertThat(consulta.get("/api/v1/documentos/modelos").getStatus()).isEqualTo(200);
        assertThat(consulta.post("/api/v1/documentos/modelos", Map.of("nome", "X " + marca(), "tipo", "ADITIVO"))
                        .getStatus())
                .isEqualTo(403);
        Navegador edita = comPermissoes(Permissao.DOCUMENTOS_EDITAR);
        JsonNode criado = corpo(
                edita.post("/api/v1/documentos/modelos", Map.of("nome", "Aditivo " + marca(), "tipo", "ADITIVO")));
        long id = criado.get("modelo").get("id").asLong();
        assertThat(edita.post(
                                "/api/v1/documentos/modelos/" + id + "/disponibilizacao",
                                Map.of("versao", rascunho(criado).get("versao").asLong()))
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.USUARIOS_CONSULTAR)
                        .get("/api/v1/documentos/campos")
                        .getStatus())
                .isEqualTo(403);
    }

    private static JsonNode rascunho(JsonNode modelo) {
        for (JsonNode v : modelo.get("versoes")) {
            if (v.get("situacao").asString().equals("RASCUNHO")) {
                return v;
            }
        }
        throw new AssertionError("Sem rascunho em " + modelo);
    }

    private static String marca() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}

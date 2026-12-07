package br.com.emconta.contratos;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ArmazenamentoIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.acesso.usuarios.Permissao;
import br.com.emconta.associados.cadastro.Documentos;
import br.com.emconta.contratos.assinatura.AssinaturaFalsa;
import br.com.emconta.contratos.nucleo.Contratos;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Contratos (M9): geração do PDF do modelo com os dados do associado, assinatura em ordem, lembretes e cancelamento. */
class ContratosIntegrationTests extends ArmazenamentoIntegracao {

    private static final String BASE = "/api/v1/contratos";

    @Autowired
    Contratos contratos;

    @Autowired
    AssinaturaFalsa assinatura;

    record Cenario(long associadoId, long ucId, long modeloId, String cpf, String nome) {}

    @Test
    void geraODocumentoComOsDadosDoAssociadoEAssinaEmOrdem() throws Exception {
        String email = emailUnico("emissor");
        criarAtivo(email, Perfil.ADMINISTRADOR);
        Navegador admin = logado(email);
        Cenario c = cenario(admin, true);

        MockHttpServletResponse criado = admin.post(BASE, novo(c));
        assertThat(criado.getStatus()).isEqualTo(201);
        JsonNode contrato = corpo(criado);
        long id = contrato.at("/resumo/id").asLong();
        assertThat(contrato.at("/resumo/situacao").asString()).isEqualTo("AGUARDANDO");
        assertThat(contrato.at("/resumo/numero").asString()).startsWith("CT-");
        assertThat(contrato.at("/modeloVersao").asInt()).isEqualTo(1);
        assertThat(contrato.at("/signatarios/0/papel").asString()).isEqualTo("ASSOCIADO");
        assertThat(contrato.at("/signatarios/0/situacao").asString()).isEqualTo("ENVIADO");
        assertThat(contrato.at("/signatarios/0/email").asString()).contains("***");
        assertThat(contrato.at("/signatarios/1/situacao").asString()).isEqualTo("PENDENTE");
        assertThat(contrato.at("/simulacao").asBoolean()).isTrue();

        // O PDF guardado tem os dados reais do associado (CPF completo, formatado) e o número do contrato.
        String texto = texto(admin.get(BASE + "/" + id + "/documento").getContentAsByteArray());
        assertThat(texto)
                .contains(c.nome())
                .contains(formatado(c.cpf()))
                .contains(contrato.at("/resumo/numero").asString());

        long associado = contrato.at("/signatarios/0/id").asLong();
        long emConta = contrato.at("/signatarios/1/id").asLong();
        String simulacao = BASE + "/" + id + "/assinaturas/simulacao";
        assertThat(codigo(admin.post(simulacao, Map.of("signatarioId", emConta, "assinou", true))))
                .isEqualTo("NAO_E_A_VEZ");
        JsonNode parcial = corpo(admin.post(simulacao, Map.of("signatarioId", associado, "assinou", true)));
        assertThat(parcial.at("/resumo/situacao").asString()).isEqualTo("PARCIAL");
        assertThat(parcial.at("/signatarios/1/situacao").asString()).isEqualTo("ENVIADO");
        JsonNode assinado = corpo(admin.post(simulacao, Map.of("signatarioId", emConta, "assinou", true)));
        assertThat(assinado.at("/resumo/situacao").asString()).isEqualTo("ASSINADO");
        assertThat(tipos(assinado)).contains("GERADO", "ENVIADO", "ASSINADO", "CONCLUIDO");

        JsonNode aviso = aguardarNotificacao(admin);
        assertThat(aviso.at("/itens/0/tipo").asString()).isEqualTo("CONTRATO_ASSINADO");
        assertThat(aviso.at("/itens/0/referenciaId").asLong()).isEqualTo(id);

        // O associado passa a ter Termo de Adesão assinado e a UC fica contratada nos candidatos.
        JsonNode candidatos =
                corpo(admin.get(BASE + "/candidatos?busca=" + c.nome().substring(0, 12)));
        JsonNode este = null;
        for (JsonNode cand : candidatos) {
            if (cand.get("id").asLong() == c.associadoId()) {
                este = cand;
            }
        }
        assertThat(este).isNotNull();
        assertThat(este.get("temAdesaoAssinada").asBoolean()).isTrue();
        assertThat(este.at("/ucs/0/contratada").asBoolean()).isTrue();
    }

    @Test
    void recusaFalhaDeEnvioLembreteECancelamento() throws Exception {
        Navegador admin = administrador();
        Cenario c = cenario(admin, true);

        // Falha no sistema de assinatura: fica em RASCUNHO e o reenvio manda ao associado.
        assinatura.falharProximoEnvio();
        JsonNode rascunho = corpo(admin.post(BASE, novo(c)));
        long id = rascunho.at("/resumo/id").asLong();
        assertThat(rascunho.at("/resumo/situacao").asString()).isEqualTo("RASCUNHO");
        assertThat(tipos(rascunho)).contains("FALHA_ENVIO");
        JsonNode enviado = corpo(admin.post(BASE + "/" + id + "/envio", null));
        assertThat(enviado.at("/resumo/situacao").asString()).isEqualTo("AGUARDANDO");
        assertThat(codigo(admin.post(BASE + "/" + id + "/envio", null))).isEqualTo("CONTRATO_JA_ENVIADO");

        // Lembrete: o signatário da vez sem assinar há o prazo do parâmetro (24 h) recebe um lembrete.
        jdbc.sql("update contrato_signatario set enviado_em = :antes where contrato_id = :c and situacao = 'ENVIADO'")
                .param("antes", Timestamp.from(Instant.now().minus(Duration.ofHours(25))))
                .param("c", id)
                .update();
        assertThat(contratos.enviarLembretes()).isGreaterThanOrEqualTo(1);
        JsonNode lembrado = corpo(admin.get(BASE + "/" + id));
        assertThat(lembrado.at("/signatarios/0/lembretes").asInt()).isEqualTo(1);
        assertThat(tipos(lembrado)).contains("LEMBRETE");

        // Cancelamento: motivo da lista; "Outro" exige o texto.
        long versao = lembrado.at("/resumo/versao").asLong();
        String cancelar = BASE + "/" + id + "/cancelamento";
        assertThat(codigo(admin.post(cancelar, Map.of("versao", versao, "motivo", "Inventado"))))
                .isEqualTo("DADOS_INVALIDOS");
        assertThat(corpo(admin.post(cancelar, Map.of("versao", versao, "motivo", "Outro")))
                        .get("campos")
                        .has("observacao"))
                .isTrue();
        JsonNode cancelado = corpo(admin.post(
                cancelar, Map.of("versao", versao, "motivo", "Outro", "observacao", "Associado pediu outra data")));
        assertThat(cancelado.at("/resumo/situacao").asString()).isEqualTo("CANCELADO");
        assertThat(cancelado.at("/motivoCancelamento").asString()).isEqualTo("Outro");
        assertThat(codigo(admin.post(
                        cancelar,
                        Map.of("versao", cancelado.at("/resumo/versao").asLong(), "motivo", "Signatário incorreto"))))
                .isEqualTo("CONTRATO_ENCERRADO");
        assertThat(assinatura.chamadas().stream().anyMatch(ch -> ch.tipo().equals("CANCELAMENTO")))
                .isTrue();

        // Recusa do associado: RECUSADO.
        JsonNode outro = corpo(admin.post(BASE, novo(c)));
        long outroId = outro.at("/resumo/id").asLong();
        JsonNode recusado = corpo(admin.post(
                BASE + "/" + outroId + "/assinaturas/simulacao",
                Map.of(
                        "signatarioId",
                        outro.at("/signatarios/0/id").asLong(),
                        "assinou",
                        false,
                        "motivo",
                        "Dados errados")));
        assertThat(recusado.at("/resumo/situacao").asString()).isEqualTo("RECUSADO");
        assertThat(recusado.at("/signatarios/0/motivoRecusa").asString()).isEqualTo("Dados errados");

        // Sem e-mail no associado, não há como assinar.
        Cenario semEmail = cenario(admin, false);
        assertThat(codigo(admin.post(BASE, novo(semEmail)))).isEqualTo("ASSOCIADO_SEM_EMAIL");
        assertThat(admin.get(BASE + "/motivos-cancelamento").getStatus()).isEqualTo(200);
    }

    @Test
    void permissoesDeConsultaEnvioECancelamento() {
        Navegador admin = administrador();
        Cenario c = cenario(admin, true);
        long id = corpo(admin.post(BASE, novo(c))).at("/resumo/id").asLong();

        Navegador consulta = comPermissoes(Permissao.CONTRATOS_CONSULTAR);
        assertThat(consulta.get(BASE).getStatus()).isEqualTo(200);
        assertThat(consulta.get(BASE + "/" + id).getStatus()).isEqualTo(200);
        assertThat(consulta.post(BASE, novo(c)).getStatus()).isEqualTo(403);
        assertThat(consulta.get(BASE + "/candidatos?busca=ab").getStatus()).isEqualTo(403);
        assertThat(consulta.post(BASE + "/" + id + "/cancelamento", Map.of("versao", 0, "motivo", "Outro"))
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR).get(BASE).getStatus())
                .isEqualTo(403);
        JsonNode lista = corpo(admin.get(BASE + "?associadoId=" + c.associadoId() + "&situacao=AGUARDANDO"));
        assertThat(lista.get("totalItens").asLong()).isEqualTo(1);
        assertThat(lista.get("contagens").get("todos").asLong()).isPositive();
    }

    // ------------------------------------------------------------------ apoio

    private Cenario cenario(Navegador admin, boolean comEmail) {
        String nome = "Contratante " + UUID.randomUUID();
        String cpf = cpfValido();
        Map<String, Object> associado = new java.util.HashMap<>(Map.of("tipo", "PF", "documento", cpf, "nome", nome));
        if (comEmail) {
            associado.put("contatos", List.of(Map.of("nome", nome, "email", "contratante@exemplo.com.br")));
        }
        MockHttpServletResponse a = admin.post("/api/v1/associados", associado);
        assertThat(a.getStatus()).isEqualTo(201);
        long associadoId = corpo(a).get("id").asLong();
        MockHttpServletResponse uc = admin.post(
                "/api/v1/associados/" + associadoId + "/ucs",
                Map.of("concessionaria", "ENERGISA_MS", "numero", numeroUc()));
        assertThat(uc.getStatus()).isEqualTo(201);
        return new Cenario(associadoId, corpo(uc).get("id").asLong(), modelo(admin), cpf, nome);
    }

    private long modelo(Navegador admin) {
        JsonNode m = corpo(admin.post(
                "/api/v1/documentos/modelos",
                Map.of("nome", "Termo de Adesão " + UUID.randomUUID(), "tipo", "ADESAO")));
        long id = m.at("/modelo/id").asLong();
        long versao = rascunho(m).get("versao").asLong();
        JsonNode salvo = corpo(admin.put(
                "/api/v1/documentos/modelos/" + id + "/rascunho",
                Map.of(
                        "versao",
                        versao,
                        "blocos",
                        List.of(
                                Map.of("tipo", "TITULO", "texto", "Contrato {{contrato_numero}}"),
                                Map.of("tipo", "PARAGRAFO", "texto", "Pelo presente, {{nome}}, CPF {{documento}}."),
                                Map.of("tipo", "UCS", "colunas", List.of("uc_numero", "uc_consumo"))))));
        admin.post(
                "/api/v1/documentos/modelos/" + id + "/disponibilizacao",
                Map.of("versao", rascunho(salvo).get("versao").asLong()));
        return id;
    }

    private static JsonNode rascunho(JsonNode modelo) {
        for (JsonNode v : modelo.get("versoes")) {
            if (v.get("situacao").asString().equals("RASCUNHO")) {
                return v;
            }
        }
        throw new AssertionError("Sem rascunho");
    }

    private static Map<String, Object> novo(Cenario c) {
        return Map.of("associadoId", c.associadoId(), "ucIds", List.of(c.ucId()), "modeloId", c.modeloId());
    }

    private static List<String> tipos(JsonNode contrato) {
        List<String> tipos = new ArrayList<>();
        contrato.get("eventos").forEach(e -> tipos.add(e.get("tipo").asString()));
        return tipos;
    }

    private static String texto(byte[] pdf) throws Exception {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(documento);
        }
    }

    private static String formatado(String cpf) {
        return cpf.substring(0, 3) + "." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-" + cpf.substring(9);
    }

    private JsonNode aguardarNotificacao(Navegador navegador) throws InterruptedException {
        Instant limite = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(limite)) {
            JsonNode pagina = corpo(navegador.get("/api/v1/notificacoes"));
            if (pagina.get("totalItens").asLong() > 0) {
                return pagina;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("A notificação não chegou em 10 s.");
    }

    private static String cpfValido() {
        while (true) {
            StringBuilder base = new StringBuilder();
            for (int i = 0; i < 9; i++) {
                base.append(ThreadLocalRandom.current().nextInt(10));
            }
            for (int dv = 0; dv < 100; dv++) {
                String candidato = base + String.format("%02d", dv);
                if (Documentos.cpfValido(candidato)) {
                    return candidato;
                }
            }
        }
    }
}

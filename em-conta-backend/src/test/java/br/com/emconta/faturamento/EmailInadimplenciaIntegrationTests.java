package br.com.emconta.faturamento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Mailpit;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.documentos.nucleo.Bloco;
import br.com.emconta.documentos.nucleo.ModelosDocumento;
import br.com.emconta.faturamento.inadimplencia.EmailInadimplencia;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Inadimplência, etapa 5: e-mail de aviso a partir de um modelo de Documentos, só com SMTP real habilitado. O teste
 * liga o envio no bean (sem outro contexto) e lê a mensagem no Mailpit do teste. Dados sintéticos.
 */
class EmailInadimplenciaIntegrationTests extends ApiIntegracao {

    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");

    @Autowired
    EmailInadimplencia email;

    @Autowired
    ModelosDocumento modelos;

    @Autowired
    JsonMapper jsonMapper;

    @Value("${mailpit.api}")
    String mailpitApi;

    private final LocalDate hoje = LocalDate.now(FUSO);

    @AfterEach
    void desligar() {
        ReflectionTestUtils.setField(email, "habilitado", false);
    }

    @Test
    void semSmtpRealNaoHaBotaoNemEnvio() {
        Navegador admin = administrador();
        JsonNode config = corpo(admin.get("/api/v1/inadimplencia/email"));
        assertThat(config.get("disponivel").asBoolean()).isFalse();
        assertThat(config.get("modelos")).isEmpty();

        long associado = associadoComUc(admin)[0];
        vencidaGdash(associado, hoje.minusDays(20), "90.00");
        sincronizar(admin);
        long caso = caso(associado);
        assertThat(admin.get("/api/v1/inadimplencia/casos/" + caso + "/email?modeloId=1")
                        .getStatus())
                .isEqualTo(409);
    }

    @Test
    void enviaOAvisoDoModeloAoContatoERegistraOContato() {
        ReflectionTestUtils.setField(email, "habilitado", true);
        Navegador admin = administrador();
        long autor = jdbc.sql("select min(id) from usuario").query(Long.class).single();
        long modelo = modeloDeAviso(autor);

        long associado = associadoComUc(admin)[0];
        String endereco = "aviso-" + UUID.randomUUID().toString().substring(0, 8) + "@exemplo.com.br";
        assertThat(admin.post(
                                "/api/v1/associados/" + associado + "/contatos",
                                Map.of("nome", "Contato Sintético", "email", endereco))
                        .getStatus())
                .isEqualTo(201);
        vencidaGdash(associado, hoje.minusDays(41), "123.45");
        sincronizar(admin);
        long caso = caso(associado);

        JsonNode config = corpo(admin.get("/api/v1/inadimplencia/email"));
        assertThat(config.get("disponivel").asBoolean()).isTrue();
        assertThat(ids(config.get("modelos"))).contains(modelo);

        JsonNode previa = corpo(admin.get("/api/v1/inadimplencia/casos/" + caso + "/email?modeloId=" + modelo));
        assertThat(previa.get("assunto").asString()).isEqualTo("Aviso de protesto");
        assertThat(previa.get("corpo").asString())
                .contains("R$ 123,45")
                .contains("há 41 dias")
                .contains(hoje.minusDays(41).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        assertThat(previa.get("destinatarios").get(0).asString()).isEqualTo(endereco);

        // Destinatário fora dos contatos: recusado, nada enviado.
        MockHttpServletResponse estranho = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/email",
                Map.of("modeloId", modelo, "destinatario", "outro@exemplo.com.br"));
        assertThat(estranho.getStatus()).isEqualTo(400);

        // Modelo sem o aviso da régua (criado antes do ajuste): não envia até informar.
        jdbc.sql("update modelo_documento set tipo_aviso = null where id = :id")
                .param("id", modelo)
                .update();
        MockHttpServletResponse semAviso = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/email", Map.of("modeloId", modelo, "destinatario", endereco));
        assertThat(semAviso.getStatus()).isEqualTo(400);
        assertThat(corpo(semAviso).get("campos").has("modeloId")).isTrue();
        jdbc.sql("update modelo_documento set tipo_aviso = 'AVISO_PROTESTO' where id = :id")
                .param("id", modelo)
                .update();
        assertThat(corpo(admin.get("/api/v1/inadimplencia/email"))
                        .get("modelos")
                        .findValue("tipoAviso")
                        .asString())
                .isEqualTo("AVISO_PROTESTO");

        Instant antes = Instant.now();
        MockHttpServletResponse enviado = admin.post(
                "/api/v1/inadimplencia/casos/" + caso + "/email", Map.of("modeloId", modelo, "destinatario", endereco));
        assertThat(enviado.getStatus()).isEqualTo(200);
        JsonNode contato = null;
        for (JsonNode e : corpo(enviado).get("eventos")) {
            if ("CONTATO".equals(e.get("tipo").asString())) {
                contato = e;
            }
        }
        assertThat(contato).isNotNull();
        assertThat(contato.get("canal").asString()).isEqualTo("EMAIL");
        // O tipo vem do modelo; o resultado é "Aviso enviado".
        assertThat(contato.get("tipoContato").asString()).isEqualTo("AVISO_PROTESTO");
        assertThat(contato.get("resultado").asString()).isEqualTo("AVISO_ENVIADO");
        assertThat(contato.get("detalhe").asString()).startsWith("E-mail enviado: Aviso sintético");
        assertThat(Instant.parse(contato.get("registradoEm").asString())).isAfterOrEqualTo(antes.minusSeconds(5));

        Mailpit caixa = new Mailpit(mailpitApi, jsonMapper);
        List<String> textos = caixa.mensagens(endereco);
        assertThat(textos).hasSize(1);
        String uc = jdbc.sql("select numero from unidade_consumidora where associado_id = :a")
                .param("a", associado)
                .query(String.class)
                .single();
        assertThat(textos.getFirst()).contains("R$ 123,45").contains("- " + uc);

        // Modelo de contrato não serve como aviso.
        long contrato = modelos.criar(autor, "Contrato sintético " + UUID.randomUUID(), ModelosDocumento.Tipo.ADESAO)
                .resumo()
                .id();
        assertThat(admin.get("/api/v1/inadimplencia/casos/" + caso + "/email?modeloId=" + contrato)
                        .getStatus())
                .isEqualTo(400);

        // Vendas não envia.
        String ven = emailUnico("ven");
        criarAtivo(ven, Perfil.VENDAS);
        assertThat(logado(ven)
                        .post(
                                "/api/v1/inadimplencia/casos/" + caso + "/email",
                                Map.of("modeloId", modelo, "destinatario", endereco))
                        .getStatus())
                .isEqualTo(403);
    }

    @Test
    void avisoDeInadimplenciaPedeOAvisoDaReguaEOsDemaisTiposNao() {
        Navegador admin = administrador();
        MockHttpServletResponse semAviso = admin.post(
                "/api/v1/documentos/modelos",
                Map.of("nome", "Aviso " + UUID.randomUUID(), "tipo", "AVISO_INADIMPLENCIA"));
        assertThat(semAviso.getStatus()).isEqualTo(400);
        MockHttpServletResponse contratoComAviso = admin.post(
                "/api/v1/documentos/modelos",
                Map.of("nome", "Adesão " + UUID.randomUUID(), "tipo", "ADESAO", "tipoAviso", "AVISO_PROTESTO"));
        assertThat(contratoComAviso.getStatus()).isEqualTo(400);
        MockHttpServletResponse criado = admin.post(
                "/api/v1/documentos/modelos",
                Map.of(
                        "nome",
                        "Aviso " + UUID.randomUUID(),
                        "tipo",
                        "AVISO_INADIMPLENCIA",
                        "tipoAviso",
                        "AVISO_JUDICIALIZACAO"));
        assertThat(criado.getStatus()).isEqualTo(201);
        JsonNode modelo = corpo(criado).get("modelo");
        assertThat(modelo.get("tipoAviso").asString()).isEqualTo("AVISO_JUDICIALIZACAO");

        // Renomear pode trocar o aviso da régua.
        JsonNode renomeado = corpo(admin.put(
                        "/api/v1/documentos/modelos/" + modelo.get("id").asLong(),
                        Map.of(
                                "versao", modelo.get("versao").asLong(),
                                "nome", modelo.get("nome").asString(),
                                "tipoAviso", "AVISO_RESCISAO")))
                .get("modelo");
        assertThat(renomeado.get("tipoAviso").asString()).isEqualTo("AVISO_RESCISAO");
    }

    @Test
    void contratoNaoUsaModeloDeAviso() {
        long autor = jdbc.sql("select min(id) from usuario").query(Long.class).single();
        long modelo = modeloDeAviso(autor);
        Navegador admin = administrador();
        long[] associadoUc = associadoComUc(admin);
        admin.post(
                "/api/v1/associados/" + associadoUc[0] + "/contatos",
                Map.of("nome", "Contato", "email", emailUnico("ct")));
        MockHttpServletResponse r = admin.post(
                "/api/v1/contratos",
                Map.of("associadoId", associadoUc[0], "ucIds", List.of(associadoUc[1]), "modeloId", modelo));
        assertThat(r.getStatus()).isEqualTo(422);
        assertThat(corpo(r).get("codigo").asString()).isEqualTo("MODELO_NAO_E_CONTRATO");
    }

    // ------------------------------------------------------------------ apoio

    private long modeloDeAviso(long autor) {
        ModelosDocumento.Modelo m = modelos.criar(
                autor,
                "Aviso sintético " + UUID.randomUUID(),
                ModelosDocumento.Tipo.AVISO_INADIMPLENCIA,
                ModelosDocumento.TipoAviso.AVISO_PROTESTO);
        long id = m.resumo().id();
        ModelosDocumento.Versao rascunho = m.versoes().stream()
                .filter(v -> v.situacao() == ModelosDocumento.Situacao.RASCUNHO)
                .findFirst()
                .orElseThrow();
        m = modelos.salvarRascunho(
                autor,
                id,
                rascunho.versao(),
                List.of(
                        new Bloco(Bloco.Tipo.TITULO, "Aviso de protesto", null),
                        new Bloco(
                                Bloco.Tipo.PARAGRAFO,
                                "Olá, {{nome}}. Há {{cobrancas_vencidas}} cobrança(s) em aberto, total de"
                                        + " {{total_vencido}}, vencida desde {{vencimento_mais_antigo}} (há {{dias_atraso}}"
                                        + " dias).",
                                null),
                        new Bloco(Bloco.Tipo.UCS, null, List.of("uc_numero"))));
        ModelosDocumento.Versao salvo = m.versoes().stream()
                .filter(v -> v.situacao() == ModelosDocumento.Situacao.RASCUNHO)
                .findFirst()
                .orElseThrow();
        modelos.disponibilizar(autor, id, salvo.versao(), "Teste");
        return id;
    }

    private static List<Long> ids(JsonNode lista) {
        java.util.ArrayList<Long> ids = new java.util.ArrayList<>();
        lista.forEach(n -> ids.add(n.get("id").asLong()));
        return ids;
    }

    private void sincronizar(Navegador admin) {
        assertThat(admin.post("/api/v1/inadimplencia/sincronizacao", Map.of()).getStatus())
                .isEqualTo(200);
    }

    private void vencidaGdash(long associado, LocalDate vencimento, String valor) {
        jdbc.sql("insert into cobranca_gdash (gdash_id, gdash_cliente_id, associado_id, vencimento, situacao,"
                        + " valor_total, importada_em, atualizada_em) values (:g, 'CLI-SINT', :a, :v, 'VENCIDA',"
                        + " :valor, now(6), now(6))")
                .param("g", "SINT-" + UUID.randomUUID().toString().substring(0, 12))
                .param("a", associado)
                .param("v", vencimento)
                .param("valor", new BigDecimal(valor))
                .update();
    }

    private long caso(long associado) {
        return jdbc.sql("select max(id) from inad_caso where associado_id = :a and situacao = 'ABERTO'")
                .param("a", associado)
                .query(Long.class)
                .single();
    }
}

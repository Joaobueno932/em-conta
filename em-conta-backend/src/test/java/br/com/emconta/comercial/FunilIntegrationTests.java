package br.com.emconta.comercial;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ArmazenamentoIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.acesso.usuarios.Permissao;
import br.com.emconta.associados.cadastro.Documentos;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Funil (M10): duplicidade, etapas sem retrocesso, contrato ligado, conversão pela assinatura, resultado e resumo. */
class FunilIntegrationTests extends ArmazenamentoIntegracao {

    private static final String BASE = "/api/v1/oportunidades";

    @Test
    void percorreOFunilEConverteNoContratoAssinado() throws Exception {
        String email = emailUnico("vendedor");
        criarAtivo(email, Perfil.ADMINISTRADOR);
        Navegador admin = logado(email);
        long eu = usuario(email);
        Instant inicio = Instant.now().minusSeconds(5);

        String nome = "Interessado " + UUID.randomUUID();
        String telefone = telefone();
        MockHttpServletResponse criada = admin.post(
                BASE, Map.of("nome", nome, "telefone", telefone, "origem", "WHATSAPP", "email", "x@exemplo.com.br"));
        assertThat(criada.getStatus()).isEqualTo(201);
        JsonNode op = corpo(criada);
        long id = op.get("id").asLong();
        assertThat(op.get("etapa").asString()).isEqualTo("OPORTUNIDADE");
        assertThat(op.get("codigo").asString()).startsWith("OP-");

        // Outra oportunidade aberta com o mesmo telefone: recusada, nada criado.
        JsonNode duplicada =
                corpo(admin.post(BASE, Map.of("nome", "Outro nome", "telefone", telefone, "origem", "LP")));
        assertThat(duplicada.get("codigo").asString()).isEqualTo("DUPLICIDADE");
        assertThat(duplicada.get("oportunidadeId").asLong()).isEqualTo(id);

        // Pular etapa não pode; negociação exige responsável.
        String contrato = BASE + "/" + id + "/contrato";
        assertThat(codigo(admin.post(contrato, Map.of("versao", 0, "contratoId", 1))))
                .isEqualTo("ETAPA_INVALIDA");
        assertThat(codigo(admin.post(BASE + "/" + id + "/negociacao", Map.of("versao", 0))))
                .isEqualTo("DADOS_INVALIDOS");
        JsonNode negociando =
                corpo(admin.post(BASE + "/" + id + "/negociacao", Map.of("versao", 0, "responsavelId", eu)));
        assertThat(negociando.get("etapa").asString()).isEqualTo("NEGOCIACAO");
        assertThat(negociando.at("/responsavel/id").asLong()).isEqualTo(eu);

        // Tarefa aberta e o filtro.
        JsonNode comTarefa = corpo(admin.post(
                BASE + "/" + id + "/tarefas",
                Map.of(
                        "titulo",
                        "Pedir a fatura",
                        "prazo",
                        LocalDate.now().minusDays(1).toString())));
        assertThat(comTarefa.get("tarefas")).hasSize(1);
        assertThat(ids(corpo(admin.get(BASE + "?tarefas=VENCIDA&busca=" + nome.substring(0, 20)))))
                .contains(id);

        // O contrato é gerado em Contratos e ligado aqui: Pendente assinatura.
        Map<String, Object> cenario = cenarioContrato(admin);
        JsonNode gerado = corpo(admin.post("/api/v1/contratos", cenario));
        long contratoId = gerado.at("/resumo/id").asLong();
        JsonNode pendente = corpo(
                admin.post(contrato, Map.of("versao", negociando.get("versao").asLong(), "contratoId", contratoId)));
        assertThat(pendente.get("etapa").asString()).isEqualTo("PENDENTE");
        assertThat(pendente.get("contratoId").asLong()).isEqualTo(contratoId);

        // Assinado por todos: a oportunidade vira Associados, com o associado do contrato.
        String simulacao = "/api/v1/contratos/" + contratoId + "/assinaturas/simulacao";
        admin.post(
                simulacao, Map.of("signatarioId", gerado.at("/signatarios/0/id").asLong(), "assinou", true));
        admin.post(
                simulacao, Map.of("signatarioId", gerado.at("/signatarios/1/id").asLong(), "assinou", true));
        JsonNode convertida = aguardarEtapa(admin, id, "ASSOCIADO");
        assertThat(convertida.get("associadoId").asLong()).isEqualTo(((Number) cenario.get("associadoId")).longValue());
        assertThat(convertida.get("resultadoEm").isNull()).isFalse();
        assertThat(codigo(admin.post(
                        BASE + "/" + id + "/perda",
                        Map.of("versao", convertida.get("versao").asLong(), "motivoId", 1))))
                .isEqualTo("RESULTADO_FINAL");

        JsonNode resumo = corpo(admin.get("/api/v1/funil/resumo?inicio=" + inicio + "&fim="
                + Instant.now().plusSeconds(5) + "&responsavelId=" + eu));
        assertThat(resumo.get("convertidas").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(resumo.get("alcancaramPendente").asLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void perdaNaoEncaixaEDuplicidadeComAssociado() {
        Navegador admin = administrador();
        JsonNode configuracao = corpo(admin.get("/api/v1/funil/configuracao"));
        assertThat(configuracao.get("etapas")).hasSize(6);
        assertThat(configuracao.get("motivosPerda")).hasSize(4);
        assertThat(configuracao.get("criterios")).hasSize(4);
        long motivo = configuracao.at("/motivosPerda/1/id").asLong();
        long criterio = configuracao.at("/criterios/0/id").asLong();

        long perdida = corpo(admin.post(
                        BASE, Map.of("nome", "Perdida " + UUID.randomUUID(), "telefone", telefone(), "origem", "LP")))
                .get("id")
                .asLong();
        assertThat(codigo(admin.post(BASE + "/" + perdida + "/perda", Map.of("versao", 0, "motivoId", 999_999))))
                .isEqualTo("DADOS_INVALIDOS");
        JsonNode p = corpo(admin.post(BASE + "/" + perdida + "/perda", Map.of("versao", 0, "motivoId", motivo)));
        assertThat(p.get("etapa").asString()).isEqualTo("PERDIDO");
        assertThat(p.get("motivoPerdaId").asLong()).isEqualTo(motivo);

        long naoEncaixa = corpo(admin.post(
                        BASE,
                        Map.of("nome", "Fora " + UUID.randomUUID(), "telefone", telefone(), "origem", "INDICACAO")))
                .get("id")
                .asLong();
        String rota = BASE + "/" + naoEncaixa + "/nao-encaixa";
        assertThat(codigo(admin.post(rota, Map.of("versao", 0, "criterioId", criterio, "evidencia", "x"))))
                .isEqualTo("DADOS_INVALIDOS");
        JsonNode n = corpo(admin.post(
                rota, Map.of("versao", 0, "criterioId", criterio, "evidencia", "Média de 120 kWh nas 3 faturas")));
        assertThat(n.get("etapa").asString()).isEqualTo("NAO_ENCAIXA");
        assertThat(n.get("resultadoTexto").asString()).contains("120 kWh");
        assertThat(codigo(admin.post(
                        BASE + "/" + naoEncaixa + "/negociacao",
                        Map.of("versao", n.get("versao").asLong()))))
                .isEqualTo("RESULTADO_FINAL");

        // Telefone ou CPF de um associado: recusado sem criar.
        String cpf = cpfValido();
        String tel = telefone();
        long associado = corpo(admin.post(
                        "/api/v1/associados",
                        Map.of(
                                "tipo",
                                "PF",
                                "documento",
                                cpf,
                                "nome",
                                "Já Associado " + UUID.randomUUID(),
                                "contatos",
                                List.of(Map.of("nome", "Contato", "telefone", tel)))))
                .get("id")
                .asLong();
        JsonNode porTelefone = corpo(admin.post(BASE, Map.of("nome", "Alguém", "telefone", tel, "origem", "LP")));
        assertThat(porTelefone.get("codigo").asString()).isEqualTo("DUPLICIDADE");
        assertThat(porTelefone.get("associadoId").asLong()).isEqualTo(associado);
        JsonNode porCpf =
                corpo(admin.post(BASE, Map.of("nome", "Alguém", "telefone", telefone(), "cpf", cpf, "origem", "LP")));
        assertThat(porCpf.get("codigo").asString()).isEqualTo("DUPLICIDADE");
        assertThat(porCpf.get("associadoId").asLong()).isEqualTo(associado);
    }

    @Test
    void permissoesDeConsultaEEdicao() {
        Navegador consulta = comPermissoes(Permissao.FUNIL_CONSULTAR);
        assertThat(consulta.get(BASE).getStatus()).isEqualTo(200);
        assertThat(consulta.get("/api/v1/funil/configuracao").getStatus()).isEqualTo(200);
        assertThat(consulta.post(BASE, Map.of("nome", "Sem permissão", "telefone", telefone(), "origem", "LP"))
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.CONTRATOS_CONSULTAR).get(BASE).getStatus())
                .isEqualTo(403);
    }

    // ------------------------------------------------------------------ apoio

    private long usuario(String email) {
        return jdbc.sql("select id from usuario where email = :e")
                .param("e", email)
                .query(Long.class)
                .single();
    }

    private JsonNode aguardarEtapa(Navegador navegador, long id, String etapa) throws InterruptedException {
        Instant limite = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(limite)) {
            JsonNode op = corpo(navegador.get(BASE + "/" + id));
            if (op.get("etapa").asString().equals(etapa)) {
                return op;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("A oportunidade não chegou a " + etapa + " em 10 s.");
    }

    private static List<Long> ids(JsonNode lista) {
        return java.util.stream.StreamSupport.stream(lista.spliterator(), false)
                .map(o -> o.get("id").asLong())
                .toList();
    }

    /** Associado com e-mail, uma UC e um modelo disponível: o corpo do POST /contratos. */
    private Map<String, Object> cenarioContrato(Navegador admin) {
        String nome = "Contratante " + UUID.randomUUID();
        long associadoId = corpo(admin.post(
                        "/api/v1/associados",
                        Map.of(
                                "tipo",
                                "PF",
                                "documento",
                                cpfValido(),
                                "nome",
                                nome,
                                "contatos",
                                List.of(Map.of("nome", nome, "email", "contratante@exemplo.com.br")))))
                .get("id")
                .asLong();
        long ucId = corpo(admin.post(
                        "/api/v1/associados/" + associadoId + "/ucs",
                        Map.of("concessionaria", "ENERGISA_MS", "numero", numeroUc())))
                .get("id")
                .asLong();
        JsonNode m = corpo(admin.post(
                "/api/v1/documentos/modelos",
                Map.of("nome", "Termo de Adesão " + UUID.randomUUID(), "tipo", "ADESAO")));
        long modeloId = m.at("/modelo/id").asLong();
        JsonNode salvo = corpo(admin.put(
                "/api/v1/documentos/modelos/" + modeloId + "/rascunho",
                Map.of(
                        "versao",
                        rascunho(m).get("versao").asLong(),
                        "blocos",
                        List.of(Map.of("tipo", "PARAGRAFO", "texto", "Pelo presente, {{nome}}.")))));
        admin.post(
                "/api/v1/documentos/modelos/" + modeloId + "/disponibilizacao",
                Map.of("versao", rascunho(salvo).get("versao").asLong()));
        return Map.of("associadoId", associadoId, "ucIds", List.of(ucId), "modeloId", modeloId);
    }

    private static JsonNode rascunho(JsonNode modelo) {
        for (JsonNode v : modelo.get("versoes")) {
            if (v.get("situacao").asString().equals("RASCUNHO")) {
                return v;
            }
        }
        throw new AssertionError("Sem rascunho");
    }

    private static String telefone() {
        return "679" + (10_000_000 + ThreadLocalRandom.current().nextInt(89_999_999));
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

package br.com.emconta.associados;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ArmazenamentoIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.acesso.usuarios.Permissao;
import br.com.emconta.acesso.usuarios.Usuario;
import br.com.emconta.associados.cadastro.Documentos;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/** Pendências cadastrais (M7): regras automáticas, abertura manual, atribuição e correção de CPF, com MySQL. */
class PendenciasIntegrationTests extends ArmazenamentoIntegracao {

    private static final String BASE = "/api/v1/pendencias";

    @Test
    void regrasAbremEFechamSozinhasConformeOCadastro() {
        Navegador admin = administrador();
        long id = novoPf(admin);

        List<String> abertas = descricoes(admin, id, "ABERTA");
        assertThat(abertas)
                .containsExactlyInAnyOrder(
                        "Documento de identificação com foto ausente",
                        "Comprovante de endereço ausente",
                        "Sem meio de contato (telefone ou e-mail)");

        // Contato novo fecha a de contato; o documento enviado fecha a dele. Quem fecha é o sistema.
        assertThat(admin.post(
                                "/api/v1/associados/" + id + "/contatos",
                                Map.of("nome", "Titular", "telefone", "67999990000"))
                        .getStatus())
                .isEqualTo(201);
        enviar(admin, id, "IDENTIFICACAO", pdf("rg " + UUID.randomUUID()));
        assertThat(descricoes(admin, id, "ABERTA")).containsExactly("Comprovante de endereço ausente");
        JsonNode resolvidas = lista(admin, id, "RESOLVIDA");
        resolvidas.get("itens").forEach(p -> {
            assertThat(p.get("automatica").asBoolean()).isTrue();
            assertThat(p.has("resolvidaPor") && !p.get("resolvidaPor").isNull()).isFalse();
        });

        // A automática não se resolve à mão: fecha quando o cadastro for corrigido.
        JsonNode aberta = lista(admin, id, "ABERTA").at("/itens/0");
        assertThat(codigo(admin.post(
                        BASE + "/" + aberta.get("id").asLong() + "/resolucao",
                        Map.of("versao", aberta.get("versao").asLong(), "motivo", "Já recebido por e-mail"))))
                .isEqualTo("PENDENCIA_AUTOMATICA");
        assertThat(codigo(admin.post(
                        BASE + "/" + aberta.get("id").asLong() + "/correcao-documento",
                        Map.of(
                                "versao",
                                aberta.get("versao").asLong(),
                                "documento",
                                cpfValido(),
                                "motivo",
                                "Digitado errado"))))
                .isEqualTo("CORRECAO_NAO_PERMITIDA");
    }

    @Test
    void documentoDuplicadoAbreNosDoisECorrecaoDeCpfSoPelaPendenciaVaiAoHistorico() {
        Navegador admin = administrador();
        long primeiro = novoPf(admin);
        long segundo = novoPf(admin);
        byte[] mesmo = pdf("comprovante " + UUID.randomUUID());
        enviar(admin, primeiro, "COMPROVANTE_ENDERECO", mesmo);
        enviar(admin, segundo, "COMPROVANTE_ENDERECO", mesmo);

        JsonNode pendencia = duplicidade(admin, segundo);
        assertThat(pendencia).isNotNull();
        assertThat(duplicidade(admin, primeiro)).isNotNull();
        JsonNode detalhe = corpo(admin.get(BASE + "/" + pendencia.get("id").asLong()));
        assertThat(detalhe.get("cadastros")).hasSize(2);
        assertThat(detalhe.at("/cadastros/0/documentoMascarado").asString()).contains("***");

        String url = BASE + "/" + pendencia.get("id").asLong() + "/correcao-documento";
        long versao = pendencia.get("versao").asLong();
        assertThat(codigo(admin.post(url, Map.of("versao", versao, "documento", "123", "motivo", "Erro"))))
                .isEqualTo("DOCUMENTO_INVALIDO");
        String doPrimeiro = corpo(admin.get("/api/v1/associados/" + primeiro))
                .get("documento")
                .asString();
        assertThat(codigo(admin.post(url, Map.of("versao", versao, "documento", doPrimeiro, "motivo", "Erro"))))
                .isIn("DOCUMENTO_JA_CADASTRADO", "DOCUMENTO_INVALIDO");
        Navegador soConsulta = comPermissoes(Permissao.PENDENCIAS_CONSULTAR, Permissao.ASSOCIADOS_CONSULTAR);
        String correto = cpfValido();
        assertThat(soConsulta
                        .post(url, Map.of("versao", versao, "documento", correto, "motivo", "CPF digitado errado"))
                        .getStatus())
                .isEqualTo(403);

        JsonNode corrigida =
                corpo(admin.post(url, Map.of("versao", versao, "documento", correto, "motivo", "CPF digitado errado")));
        assertThat(corrigida.at("/pendencia/situacao").asString()).isEqualTo("RESOLVIDA");
        assertThat(corrigida.at("/pendencia/resolucao").asString()).isEqualTo("CPF digitado errado");
        List<String> tipos = new ArrayList<>();
        corrigida.get("eventos").forEach(e -> tipos.add(e.get("tipo").asString()));
        assertThat(tipos).containsExactly("IDENTIFICADA", "DOCUMENTO_CORRIGIDO", "RESOLVIDA");

        JsonNode historico = corpo(admin.get("/api/v1/associados/" + segundo + "/historico"));
        JsonNode ultimo = historico.at("/itens/0");
        assertThat(ultimo.get("referencia").asString()).contains("CPF digitado errado");
        assertThat(ultimo.toString()).contains("documento").doesNotContain(correto);

        // Revisada por uma pessoa, a duplicidade do par não reabre na próxima conferência.
        enviar(admin, segundo, "IDENTIFICACAO", pdf("rg " + UUID.randomUUID()));
        assertThat(duplicidade(admin, segundo)).isNull();
    }

    @Test
    void manualComResponsavelAvisaQuemRecebeEExigeAPermissaoDeTratar() throws Exception {
        Navegador admin = administrador();
        String email = emailUnico("responsavel");
        Usuario responsavel = criarAtivo(email, Perfil.ADMINISTRADOR);
        Navegador ele = logado(email);
        long associado = novoPf(admin);

        Navegador soConsulta = comPermissoes(Permissao.PENDENCIAS_CONSULTAR);
        assertThat(soConsulta.get(BASE).getStatus()).isEqualTo(200);
        assertThat(soConsulta
                        .post(BASE, Map.of("associadoId", associado, "categoria", "CADASTRO", "descricao", "Endereço"))
                        .getStatus())
                .isEqualTo(403);

        MockHttpServletResponse criada = admin.post(
                BASE,
                Map.of(
                        "associadoId",
                        associado,
                        "categoria",
                        "CADASTRO",
                        "descricao",
                        "Endereço incompleto",
                        "responsavelId",
                        responsavel.getId()));
        assertThat(criada.getStatus()).isEqualTo(201);
        JsonNode pendencia = corpo(criada).get("pendencia");
        assertThat(pendencia.get("automatica").asBoolean()).isFalse();
        assertThat(pendencia.at("/responsavel/id").asLong()).isEqualTo(responsavel.getId());

        JsonNode aviso = aguardarNotificacao(ele);
        assertThat(aviso.at("/itens/0/tipo").asString()).isEqualTo("PENDENCIA_ATRIBUIDA");
        assertThat(aviso.at("/itens/0/referenciaTipo").asString()).isEqualTo("PENDENCIA");

        assertThat(lista(admin, null, "ABERTA", "&responsavelId=" + responsavel.getId())
                        .get("totalItens")
                        .asLong())
                .isEqualTo(1);
        long id = pendencia.get("id").asLong();
        assertThat(codigo(admin.post(BASE + "/" + id + "/resolucao", Map.of("versao", 9, "motivo", "x"))))
                .isEqualTo("CONFLITO_CONCORRENTE");
        JsonNode resolvida = corpo(admin.post(
                BASE + "/" + id + "/resolucao",
                Map.of("versao", pendencia.get("versao").asLong(), "motivo", "Endereço confirmado por telefone")));
        assertThat(resolvida.at("/pendencia/situacao").asString()).isEqualTo("RESOLVIDA");
        assertThat(resolvida.at("/pendencia/resolvidaPor/nome").asString()).startsWith("Pessoa ");
        assertThat(lista(admin, null, "ABERTA", "")
                        .get("contagens")
                        .get("abertas")
                        .asLong())
                .isPositive();
        assertThat(admin.post(BASE + "/verificacao", null).getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ apoio

    private long novoPf(Navegador admin) {
        MockHttpServletResponse r = admin.post(
                "/api/v1/associados",
                Map.of("tipo", "PF", "documento", cpfValido(), "nome", "Pessoa Física " + UUID.randomUUID()));
        assertThat(r.getStatus()).isEqualTo(201);
        return corpo(r).get("id").asLong();
    }

    private void enviar(Navegador admin, long associado, String tipo, byte[] conteudo) {
        MockHttpServletResponse r = admin.multipart(
                "/api/v1/associados/" + associado + "/documentos",
                new MockMultipartFile("arquivo", "doc.pdf", "application/pdf", conteudo),
                Map.of("tipo", tipo));
        assertThat(r.getStatus()).isEqualTo(201);
    }

    private static byte[] pdf(String marca) {
        return ("%PDF-1.4\n%" + marca + "\n1 0 obj\n<<>>\nendobj\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);
    }

    private JsonNode lista(Navegador admin, Long associado, String situacao) {
        return lista(admin, associado, situacao, "");
    }

    private JsonNode lista(Navegador admin, Long associado, String situacao, String extra) {
        return corpo(admin.get(BASE + "?situacao=" + situacao + "&tamanho=50"
                + (associado == null ? "" : "&associadoId=" + associado) + extra));
    }

    private List<String> descricoes(Navegador admin, long associado, String situacao) {
        List<String> lista = new ArrayList<>();
        lista(admin, associado, situacao)
                .get("itens")
                .forEach(p -> lista.add(p.get("descricao").asString()));
        return lista;
    }

    private JsonNode duplicidade(Navegador admin, long associado) {
        for (JsonNode p : lista(admin, associado, "ABERTA").get("itens")) {
            if (p.get("categoria").asString().equals("DUPLICIDADE")) {
                return p;
            }
        }
        return null;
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

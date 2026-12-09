package br.com.emconta.configuracoes;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Empresa, parâmetros do sistema e auditoria das configurações, sobre MySQL real. */
class ConfiguracoesIntegrationTests extends ApiIntegracao {

    @Test
    void parametrosNascemComOsValoresDaEspecificacaoEOSemValorFicaPendente() {
        Navegador admin = administrador();
        Map<String, JsonNode> porChave = parametros(admin);
        assertThat(porChave.keySet())
                .containsExactlyInAnyOrder(
                        "LEMBRETE_ASSINATURA_HORAS",
                        "INADIMPLENCIA_DESCADASTRAMENTO_DIAS",
                        "PRAZO_DESCADASTRO_DIAS",
                        "INADIMPLENCIA_LIMITACAO_RATEIO_DIAS",
                        "COBRANCA_DESCONTO_PERCENTUAL",
                        "COBRANCA_DIA_VENCIMENTO",
                        "COMISSAO_PERCENTUAL");
        assertThat(porChave.get("LEMBRETE_ASSINATURA_HORAS").get("unidade").asString())
                .isEqualTo("HORAS");
        assertThat(porChave.get("LEMBRETE_ASSINATURA_HORAS").get("origem").asString())
                .isEqualTo("RN-CON-06");

        // Os valores atuais podem ter sido alterados por outros testes; o inicial fica na auditoria.
        assertThat(inicial(admin, "LEMBRETE_ASSINATURA_HORAS").get("depois").asString())
                .isEqualTo("24");
        assertThat(inicial(admin, "INADIMPLENCIA_DESCADASTRAMENTO_DIAS")
                        .get("depois")
                        .asString())
                .isEqualTo("60");
        JsonNode prazo = inicial(admin, "PRAZO_DESCADASTRO_DIAS");
        assertThat(prazo.get("depois").asString()).isEqualTo("90");
        assertThat(prazo.get("autor").isNull()).isTrue();
        assertThat(prazo.get("justificativa").asString()).contains("RN-SAI-06");
        // Sem valor no documento: nasce vazio, sem registro de valor inicial.
        assertThat(inicial(admin, "INADIMPLENCIA_LIMITACAO_RATEIO_DIAS")).isNull();
    }

    @Test
    void alterarParametroExigeJustificativaLimitesEVersaoERegistraAntesEDepois() {
        Navegador admin = administrador();
        JsonNode atual = parametros(admin).get("PRAZO_DESCADASTRO_DIAS");
        String url = "/api/v1/parametros/PRAZO_DESCADASTRO_DIAS";
        long versao = atual.get("versao").asLong();
        int antes = atual.get("valor").asInt();
        int novo = antes == 91 ? 92 : 91;

        MockHttpServletResponse semJustificativa =
                admin.put(url, Map.of("versao", versao, "valor", novo, "justificativa", "curta"));
        assertThat(semJustificativa.getStatus()).isEqualTo(400);
        assertThat(corpo(semJustificativa).get("campos").has("justificativa")).isTrue();
        assertThat(corpo(admin.put(url, Map.of("versao", versao, "valor", 0, "justificativa", "Ajuste de teste ok")))
                        .get("campos")
                        .has("valor"))
                .isTrue();
        Map<String, Object> semValor = new HashMap<>(Map.of("versao", versao, "justificativa", "Ajuste de teste ok"));
        assertThat(corpo(admin.put(url, semValor)).get("campos").has("valor")).isTrue();

        MockHttpServletResponse alterado = admin.put(
                url, Map.of("versao", versao, "valor", novo, "justificativa", "Prazo confirmado com a operação"));
        assertThat(alterado.getStatus()).isEqualTo(200);
        assertThat(corpo(alterado).get("valor").asInt()).isEqualTo(novo);
        assertThat(corpo(alterado).get("atualizadoPor").get("nome").asString()).startsWith("Pessoa ");
        assertThat(codigo(
                        admin.put(url, Map.of("versao", versao, "valor", 100, "justificativa", "Versão antiga aqui"))))
                .isEqualTo("CONFLITO_CONCORRENTE");

        JsonNode ultimo = corpo(admin.get(url + "/historico")).get("itens").get(0);
        assertThat(ultimo.get("antes").asString()).isEqualTo(String.valueOf(antes));
        assertThat(ultimo.get("depois").asString()).isEqualTo(String.valueOf(novo));
        assertThat(ultimo.get("justificativa").asString()).isEqualTo("Prazo confirmado com a operação");
        assertThat(ultimo.get("referenciaRotulo").asString()).isEqualTo("Prazo para o descadastro na concessionária");

        // A auditoria geral mostra a mesma alteração e filtra por área.
        JsonNode auditoria = corpo(admin.get("/api/v1/auditoria?area=PARAMETROS&tamanho=5"));
        assertThat(auditoria.get("itens").get(0).get("id").asLong())
                .isEqualTo(ultimo.get("id").asLong());
        // Chave fora do catálogo: recusada antes de qualquer gravação.
        assertThat(admin.put(
                                "/api/v1/parametros/INEXISTENTE",
                                Map.of("versao", 0, "valor", 1, "justificativa", "Chave inexistente aqui"))
                        .getStatus())
                .isEqualTo(400);
    }

    @Test
    void preencherParametroSemValor() {
        Navegador admin = administrador();
        JsonNode pendente = parametros(admin).get("INADIMPLENCIA_LIMITACAO_RATEIO_DIAS");
        boolean vazio = pendente.get("valor").isNull();
        int novo = vazio || pendente.get("valor").asInt() != 30 ? 30 : 31;
        MockHttpServletResponse preenchido = admin.put(
                "/api/v1/parametros/INADIMPLENCIA_LIMITACAO_RATEIO_DIAS",
                Map.of(
                        "versao",
                        pendente.get("versao").asLong(),
                        "valor",
                        novo,
                        "justificativa",
                        "Definido pela gestão para teste"));
        assertThat(preenchido.getStatus()).isEqualTo(200);
        JsonNode ultimo = corpo(admin.get("/api/v1/parametros/INADIMPLENCIA_LIMITACAO_RATEIO_DIAS/historico"))
                .get("itens")
                .get(0);
        assertThat(ultimo.get("antes").isNull()).isEqualTo(vazio);
        assertThat(ultimo.get("depois").asString()).isEqualTo(String.valueOf(novo));
    }

    @Test
    void empresaValidaCamposEAuditaCadaCampoAlterado() {
        Navegador admin = administrador();
        JsonNode atual = corpo(admin.get("/api/v1/empresa"));
        String url = "/api/v1/empresa";

        long versao = atual.get("versao").asLong();
        String razao = "Em Conta Energia Ltda";
        // Razão social e CNPJ são obrigatórios (decisão provisória de 06/12/2026).
        assertThat(campoComErro(admin, Map.of("versao", versao, "cnpj", "11.222.333/0001-81")))
                .isEqualTo("razaoSocial");
        assertThat(campoComErro(admin, Map.of("versao", versao, "razaoSocial", razao)))
                .isEqualTo("cnpj");
        assertThat(campoComErro(admin, Map.of("versao", versao, "razaoSocial", razao, "cnpj", "11.222.333/0001-80")))
                .isEqualTo("cnpj");
        assertThat(campoComErro(
                        admin,
                        Map.of(
                                "versao",
                                versao,
                                "razaoSocial",
                                razao,
                                "cnpj",
                                "11222333000181",
                                "email",
                                "sem-arroba")))
                .isEqualTo("email");

        Map<String, Object> dados = new HashMap<>();
        dados.put("versao", atual.get("versao").asLong());
        dados.put("razaoSocial", "Em Conta Energia Ltda " + System.nanoTime());
        dados.put("cnpj", "11.222.333/0001-81");
        dados.put("email", "Contato@EmConta.com.br");
        dados.put("telefone", "(67) 3333-0000");
        dados.put("cidade", "Campo Grande");
        dados.put("uf", "ms");
        dados.put("cep", "79.000-000");
        dados.put("justificativa", "Cadastro inicial da empresa");
        MockHttpServletResponse salvo = admin.put(url, dados);
        assertThat(salvo.getStatus()).isEqualTo(200);
        JsonNode empresa = corpo(salvo);
        assertThat(empresa.get("cnpj").asString()).isEqualTo("11222333000181");
        assertThat(empresa.get("email").asString()).isEqualTo("contato@emconta.com.br");
        assertThat(empresa.get("uf").asString()).isEqualTo("MS");
        assertThat(empresa.get("atualizadoPor").get("nome").asString()).startsWith("Pessoa ");

        JsonNode auditoria = corpo(admin.get("/api/v1/auditoria?area=EMPRESA&tamanho=20"));
        List<String> campos = new ArrayList<>();
        auditoria.get("itens").forEach(r -> {
            if (r.get("justificativa").asString().equals("Cadastro inicial da empresa")) {
                campos.add(r.get("campo").asString());
            }
        });
        assertThat(campos).contains("razaoSocial", "cnpj", "email", "telefone", "cidade", "uf", "cep");
        assertThat(codigo(admin.put(url, Map.of("versao", versao, "razaoSocial", razao, "cnpj", "11222333000181"))))
                .isEqualTo("CONFLITO_CONCORRENTE");
    }

    @Test
    void auditoriaUnificadaJuntaSegurancaConfiguracoesECadastroEFiltraPorTipo() {
        Navegador admin = administrador();
        // O login do administrador já gerou eventos de segurança; a especificação, os valores iniciais.
        JsonNode todos = corpo(admin.get("/api/v1/auditoria?tamanho=100"));
        List<String> tipos = new ArrayList<>();
        todos.get("itens").forEach(r -> tipos.add(r.get("tipo").asString()));
        assertThat(tipos).contains("SEGURANCA");
        long seguranca = corpo(admin.get("/api/v1/auditoria?tipo=SEGURANCA&tamanho=1"))
                .get("totalItens")
                .asLong();
        long configuracoes = corpo(admin.get("/api/v1/auditoria?tipo=CONFIGURACOES&tamanho=1"))
                .get("totalItens")
                .asLong();
        long cadastro = corpo(admin.get("/api/v1/auditoria?tipo=CADASTRO&tamanho=1"))
                .get("totalItens")
                .asLong();
        assertThat(configuracoes).isGreaterThanOrEqualTo(3);
        // Contado depois das partes: registros novos só podem aumentar o total.
        long total = corpo(admin.get("/api/v1/auditoria?tamanho=1"))
                .get("totalItens")
                .asLong();
        assertThat(total).isGreaterThanOrEqualTo(seguranca + configuracoes + cadastro);

        JsonNode soSeguranca = corpo(admin.get("/api/v1/auditoria?tipo=SEGURANCA&tamanho=20"));
        soSeguranca.get("itens").forEach(r -> {
            assertThat(r.get("tipo").asString()).isEqualTo("SEGURANCA");
            assertThat(r.has("ip")).isFalse();
        });
        // Da mais recente para a mais antiga, juntando as fontes.
        List<String> datas = new ArrayList<>();
        todos.get("itens").forEach(r -> datas.add(r.get("ocorridoEm").asString()));
        assertThat(datas).isSortedAccordingTo((a, b) -> Instant.parse(b).compareTo(Instant.parse(a)));
        assertThat(admin.get("/api/v1/auditoria?tipo=OUTRO").getStatus()).isEqualTo(400);
    }

    private String campoComErro(Navegador admin, Map<String, Object> corpo) {
        JsonNode problema = corpo(admin.put("/api/v1/empresa", corpo));
        return problema.get("campos").propertyNames().iterator().next();
    }

    @Test
    void permissoesDeConsultaEdicaoEAuditoria() {
        Navegador anonimo = new Navegador(mvc, json);
        assertThat(anonimo.get("/api/v1/empresa").getStatus()).isEqualTo(401);
        assertThat(anonimo.get("/api/v1/auditoria").getStatus()).isEqualTo(401);

        Navegador consulta = comPermissoes(Permissao.CONFIGURACOES_CONSULTAR);
        assertThat(consulta.get("/api/v1/empresa").getStatus()).isEqualTo(200);
        assertThat(consulta.get("/api/v1/parametros").getStatus()).isEqualTo(200);
        assertThat(consulta.put("/api/v1/empresa", Map.of("versao", 0)).getStatus())
                .isEqualTo(403);
        assertThat(consulta.get("/api/v1/auditoria").getStatus()).isEqualTo(403);
        assertThat(comPermissoes(Permissao.AUDITORIA_CONSULTAR)
                        .get("/api/v1/auditoria")
                        .getStatus())
                .isEqualTo(200);
        assertThat(comPermissoes(Permissao.USUARIOS_CONSULTAR)
                        .get("/api/v1/parametros")
                        .getStatus())
                .isEqualTo(403);
        // A auditoria não aceita escrita.
        assertThat(administrador().post("/api/v1/auditoria", Map.of()).getStatus())
                .isIn(403, 405);
    }

    /** Registro VALOR_INICIAL do parâmetro (o mais antigo do histórico), ou nulo. */
    private JsonNode inicial(Navegador admin, String chave) {
        for (JsonNode r : corpo(admin.get("/api/v1/parametros/" + chave + "/historico?tamanho=50"))
                .get("itens")) {
            if (r.get("acao").asString().equals("VALOR_INICIAL")) {
                return r;
            }
        }
        return null;
    }

    private Map<String, JsonNode> parametros(Navegador admin) {
        Map<String, JsonNode> porChave = new HashMap<>();
        corpo(admin.get("/api/v1/parametros"))
                .forEach(p -> porChave.put(p.get("chave").asString(), p));
        return porChave;
    }
}

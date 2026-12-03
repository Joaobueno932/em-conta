package br.com.emconta.associados;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.associados.cadastro.Documentos;
import br.com.emconta.associados.cadastro.TipoPessoa;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Complemento cadastral do associado (NA-01 a NA-05, ED-01, AD-01 e AD-07): campos opcionais e histórico. */
class ComplementoAssociadoIntegrationTests extends ApiIntegracao {

    @Test
    void cadastraPfComComplementoEDevolveNaFicha() {
        Navegador admin = administrador();
        Map<String, Object> corpo = pf();
        corpo.put("numeroCliente", " 282334590 ");
        corpo.put("origem", "INDICACAO");
        corpo.put("concessionaria", "ENERGISA_MS");
        corpo.put(
                "endereco",
                endereco("79.002-000", "Rua 14 de Julho", "1200", "Sala 3", "Centro", "Campo Grande", "ms"));
        corpo.put(
                "dadosPessoais",
                Map.of(
                        "nascimento", "1985-04-12",
                        "genero", "FEMININO",
                        "estadoCivil", "CASADO",
                        "nacionalidade", "BRASILEIRA",
                        "naturalidade", "Dourados / MS"));
        corpo.put("comunicacao", Map.of("relatorioEmail", true, "relatorioWhatsapp", false, "acessoPortal", true));

        MockHttpServletResponse criado = admin.post("/api/v1/associados", corpo);
        assertThat(criado.getStatus()).isEqualTo(201);
        long id = corpo(criado).get("id").asLong();

        JsonNode ficha = corpo(admin.get("/api/v1/associados/" + id));
        assertThat(ficha.get("numeroCliente").asString()).isEqualTo("282334590");
        assertThat(ficha.get("origem").asString()).isEqualTo("INDICACAO");
        assertThat(ficha.get("concessionaria").asString()).isEqualTo("ENERGISA_MS");
        JsonNode endereco = ficha.get("endereco");
        assertThat(endereco.get("cep").asString()).isEqualTo("79002000");
        assertThat(endereco.get("uf").asString()).isEqualTo("MS");
        assertThat(endereco.get("cidade").asString()).isEqualTo("Campo Grande");
        JsonNode pessoais = ficha.get("dadosPessoais");
        assertThat(pessoais.get("nascimento").asString()).isEqualTo("1985-04-12");
        assertThat(pessoais.get("genero").asString()).isEqualTo("FEMININO");
        assertThat(pessoais.get("naturalidade").asString()).isEqualTo("Dourados / MS");
        assertThat(ficha.get("comunicacao").get("relatorioEmail").asBoolean()).isTrue();
        assertThat(ficha.get("comunicacao").get("relatorioWhatsapp").asBoolean())
                .isFalse();
        assertThat(ficha.get("comunicacao").get("acessoPortal").asBoolean()).isTrue();
    }

    @Test
    void complementoEOpcionalEPjNaoTemDadosPessoais() {
        Navegador admin = administrador();
        MockHttpServletResponse pj = admin.post(
                "/api/v1/associados",
                Map.of("tipo", "PJ", "documento", cnpjValido(), "nome", "Empresa sem complemento"));
        assertThat(pj.getStatus()).isEqualTo(201);
        JsonNode ficha = corpo(pj);
        assertThat(ficha.get("numeroCliente").isNull()).isTrue();
        assertThat(ficha.get("dadosPessoais").isNull()).isTrue();
        assertThat(ficha.get("endereco").get("cep").isNull()).isTrue();
        assertThat(ficha.get("comunicacao").get("acessoPortal").asBoolean()).isFalse();

        MockHttpServletResponse pessoaisEmPj = admin.post(
                "/api/v1/associados",
                Map.of(
                        "tipo",
                        "PJ",
                        "documento",
                        cnpjValido(),
                        "nome",
                        "Empresa",
                        "dadosPessoais",
                        Map.of("genero", "OUTRO")));
        assertThat(pessoaisEmPj.getStatus()).isEqualTo(400);
        assertThat(corpo(pessoaisEmPj).get("campos").get("dadosPessoais").asString())
                .isEqualTo("Dados pessoais se aplicam somente a pessoa física.");
    }

    @Test
    void recusaCepUfNascimentoEOpcoesForaDaLista() {
        Navegador admin = administrador();

        Map<String, Object> cep = pf();
        cep.put("endereco", endereco("7900-200", null, null, null, null, null, null));
        MockHttpServletResponse cepInvalido = admin.post("/api/v1/associados", cep);
        assertThat(cepInvalido.getStatus()).isEqualTo(400);
        assertThat(corpo(cepInvalido).get("campos").get("endereco.cep").asString())
                .isEqualTo("CEP deve ter 8 dígitos.");

        Map<String, Object> uf = pf();
        uf.put("endereco", endereco(null, null, null, null, null, "Campo Grande", "XX"));
        assertThat(corpo(admin.post("/api/v1/associados", uf)).get("campos").has("endereco.uf"))
                .isTrue();

        Map<String, Object> futuro = pf();
        futuro.put(
                "dadosPessoais",
                Map.of("nascimento", LocalDate.now().plusDays(2).toString()));
        assertThat(corpo(admin.post("/api/v1/associados", futuro))
                        .get("campos")
                        .get("dadosPessoais.nascimento")
                        .asString())
                .isEqualTo("Data de nascimento inválida.");

        Map<String, Object> origem = pf();
        origem.put("origem", "FEIRA");
        assertThat(admin.post("/api/v1/associados", origem).getStatus()).isEqualTo(400);

        Map<String, Object> numero = pf();
        numero.put("numeroCliente", "9".repeat(31));
        assertThat(corpo(admin.post("/api/v1/associados", numero)).get("campos").has("numeroCliente"))
                .isTrue();
    }

    @Test
    void edicaoSubstituiOComplementoERegistraHistoricoSemValoresPessoais() {
        Navegador admin = administrador();
        Map<String, Object> novo = pf();
        novo.put("origem", "WHATSAPP");
        novo.put("endereco", endereco("79002000", "Rua A", "10", null, "Centro", "Campo Grande", "MS"));
        novo.put("dadosPessoais", Map.of("nascimento", "1990-01-01", "genero", "MASCULINO"));
        JsonNode criado = corpo(admin.post("/api/v1/associados", novo));
        long id = criado.get("id").asLong();

        Map<String, Object> edicao = new HashMap<>();
        edicao.put("versao", criado.get("versao").asLong());
        edicao.put("nome", criado.get("nome").asString());
        edicao.put("numeroCliente", "123");
        edicao.put("origem", "INDICACAO");
        edicao.put("endereco", endereco("79002000", "Rua B", "10", null, "Centro", "Campo Grande", "MS"));
        edicao.put("dadosPessoais", Map.of("nascimento", "1990-01-02", "genero", "MASCULINO"));
        edicao.put("comunicacao", Map.of("relatorioEmail", true, "relatorioWhatsapp", false, "acessoPortal", false));
        MockHttpServletResponse editado = admin.put("/api/v1/associados/" + id, edicao);
        assertThat(editado.getStatus()).isEqualTo(200);
        assertThat(corpo(editado).get("origem").asString()).isEqualTo("INDICACAO");
        assertThat(corpo(editado).get("endereco").get("logradouro").asString()).isEqualTo("Rua B");

        JsonNode registro = corpo(admin.get("/api/v1/associados/" + id + "/historico"))
                .get("itens")
                .get(0);
        assertThat(registro.get("acao").asString()).isEqualTo("ASSOCIADO_ALTERADO");
        Map<String, JsonNode> alteracoes = new LinkedHashMap<>();
        registro.get("alteracoes").forEach(a -> alteracoes.put(a.get("campo").asString(), a));
        assertThat(alteracoes).containsOnlyKeys("numeroCliente", "origem", "endereco", "nascimento", "relatorioEmail");
        assertThat(alteracoes.get("origem").get("antes").asString()).isEqualTo("WhatsApp");
        assertThat(alteracoes.get("origem").get("depois").asString()).isEqualTo("Indicação");
        assertThat(alteracoes.get("relatorioEmail").get("depois").asString()).isEqualTo("Sim");
        assertThat(alteracoes.get("endereco").get("antes").isNull()).isTrue();
        assertThat(alteracoes.get("endereco").get("depois").isNull()).isTrue();
        assertThat(alteracoes.get("nascimento").get("depois").isNull()).isTrue();
        assertThat(registro.toString()).doesNotContain("Rua B").doesNotContain("1990-01-02");

        // PUT substitui: o que não vem fica vazio.
        MockHttpServletResponse limpo = admin.put(
                "/api/v1/associados/" + id,
                Map.of(
                        "versao",
                        corpo(editado).get("versao").asLong(),
                        "nome",
                        criado.get("nome").asString()));
        assertThat(limpo.getStatus()).isEqualTo(200);
        assertThat(corpo(limpo).get("origem").isNull()).isTrue();
        assertThat(corpo(limpo).get("endereco").get("logradouro").isNull()).isTrue();
        assertThat(corpo(limpo).get("dadosPessoais").get("genero").isNull()).isTrue();
    }

    @Test
    void cadastroRegistraOComplementoInformadoNoHistorico() {
        Navegador admin = administrador();
        Map<String, Object> novo = pf();
        novo.put("origem", "LP_NOVO");
        novo.put("dadosPessoais", Map.of("estadoCivil", "SOLTEIRO"));
        long id = corpo(admin.post("/api/v1/associados", novo)).get("id").asLong();

        JsonNode registro = corpo(admin.get("/api/v1/associados/" + id + "/historico"))
                .get("itens")
                .get(0);
        List<String> campos = new ArrayList<>();
        registro.get("alteracoes").forEach(a -> campos.add(a.get("campo").asString()));
        assertThat(campos).contains("origem", "estadoCivil").doesNotContain("relatorioEmail", "endereco");
        assertThat(registro.toString()).doesNotContain("SOLTEIRO");
    }

    private static Map<String, Object> pf() {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("tipo", "PF");
        corpo.put("documento", Documentos.formatar(TipoPessoa.PF, cpfValido()));
        corpo.put("nome", "Larissa Moreira Santos");
        return corpo;
    }

    private static Map<String, Object> endereco(
            String cep, String logradouro, String numero, String complemento, String bairro, String cidade, String uf) {
        Map<String, Object> e = new HashMap<>();
        e.put("cep", cep);
        e.put("logradouro", logradouro);
        e.put("numero", numero);
        e.put("complemento", complemento);
        e.put("bairro", bairro);
        e.put("cidade", cidade);
        e.put("uf", uf);
        return e;
    }

    private static String cpfValido() {
        return AssociadosIntegrationTests.cpfValido();
    }
}

package br.com.emconta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Contratos versionados dos três grupos do OpenAPI ({@code contract/}) e a completude da documentação: toda
 * operação tem descrição com regra de negócio, o {@code security} do grupo e o corpo {@code Problema} nos erros.
 *
 * <p>Para atualizar após mudar a API: {@code ./mvnw test -Dtest=OpenApiContractTests -Dcontract.update=true}; depois,
 * no frontend, {@code npm run contract:update -- ../em-conta-backend/contract/openapi.json} e {@code npm run api-docs}.
 */
@SpringBootTest(properties = {"springdoc.api-docs.enabled=true", "emconta.security.openapi-public=true"})
@AutoConfigureMockMvc
@ActiveProfiles("api")
@Import(TestcontainersConfiguration.class)
class OpenApiContractTests {

    /** Grupo → arquivo versionado. O interno continua em openapi.json (é o contrato do frontend). */
    private static final Map<String, Path> CONTRATOS = Map.of(
            "interna", Path.of("contract", "openapi.json"),
            "cliente", Path.of("contract", "openapi-cliente.json"),
            "integracoes", Path.of("contract", "openapi-integracoes.json"));

    private static final Set<String> METODOS = Set.of("get", "post", "put", "patch", "delete");

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper jsonMapper;

    @Test
    void contratosVersionadosCorrespondemAApi() throws Exception {
        for (Map.Entry<String, Path> contrato : CONTRATOS.entrySet()) {
            JsonNode atual = grupo(contrato.getKey());
            if (Boolean.getBoolean("contract.update")) {
                Files.writeString(
                        contrato.getValue(),
                        jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(atual) + "\n");
            }
            assertThat(contrato.getValue())
                    .as(contrato.getValue() + " ausente; rode com -Dcontract.update=true")
                    .exists();
            assertThat(atual)
                    .as(contrato.getValue() + " desatualizado; rode com -Dcontract.update=true")
                    .isEqualTo(jsonMapper.readTree(Files.readString(contrato.getValue())));
        }
    }

    @Test
    void todaOperacaoTemDescricaoSegurancaEErrosDocumentados() throws Exception {
        List<String> problemas = new ArrayList<>();
        int operacoes = 0;
        for (String nome : CONTRATOS.keySet()) {
            JsonNode doc = grupo(nome);
            for (Map.Entry<String, JsonNode> caminho : doc.get("paths").properties()) {
                for (Map.Entry<String, JsonNode> op : caminho.getValue().properties()) {
                    if (!METODOS.contains(op.getKey())) {
                        continue;
                    }
                    operacoes++;
                    String rota = nome + " " + op.getKey().toUpperCase() + " " + caminho.getKey();
                    boolean doCliente = caminho.getKey().startsWith("/api/v1/cliente/");
                    boolean webhook = caminho.getKey().endsWith("/webhook");
                    boolean noGrupoCerto = switch (nome) {
                        case "cliente" -> doCliente;
                        case "integracoes" -> webhook;
                        default -> !doCliente && !webhook;
                    };
                    if (!noGrupoCerto) {
                        problemas.add(rota + ": rota fora do seu grupo");
                    }
                    JsonNode o = op.getValue();
                    if (o.has("x-sem-descricao")
                            || o.path("description").asString("").isBlank()) {
                        problemas.add(rota + ": sem descrição (anotação ou openapi/descricoes.yml)");
                    }
                    if (!o.has("security")) {
                        problemas.add(rota + ": sem security");
                    }
                    JsonNode seguranca = o.path("security");
                    String esquemas = seguranca.toString();
                    switch (nome) {
                        case "cliente" -> {
                            if (!seguranca.isEmpty() && !esquemas.contains("bearerCliente")) {
                                problemas.add(rota + ": rota do cliente sem bearerCliente");
                            }
                        }
                        case "interna" -> {
                            if (!seguranca.isEmpty() && !esquemas.contains("sessaoCookie")) {
                                problemas.add(rota + ": rota interna sem sessaoCookie");
                            }
                            if (!seguranca.isEmpty() && !op.getKey().equals("get") && !esquemas.contains("csrf")) {
                                problemas.add(rota + ": rota interna que altera dados sem csrf");
                            }
                        }
                        default -> {
                            if (!seguranca.isEmpty()) {
                                problemas.add(rota + ": webhook não usa autenticação de usuário");
                            }
                        }
                    }
                    if (!nome.equals("integracoes")) {
                        for (Map.Entry<String, JsonNode> r : o.path("responses").properties()) {
                            if ((r.getKey().startsWith("4") || r.getKey().startsWith("5"))
                                    && !r.getValue().path("content").toString().contains("Problema")) {
                                problemas.add(rota + " " + r.getKey() + ": erro sem o corpo Problema");
                            }
                        }
                    }
                }
            }
        }
        assertThat(operacoes).as("operações documentadas").isGreaterThan(250);
        assertThat(problemas).as("documentação incompleta").isEmpty();
    }

    private JsonNode grupo(String nome) throws Exception {
        String corpo = mvc.perform(get("/v3/api-docs/" + nome))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return jsonMapper.readTree(corpo);
    }
}

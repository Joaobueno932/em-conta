package br.com.emconta;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * A permissão que a documentação mostra é a que o filtro cobra. Para cada operação do grupo interno, lê a exigência
 * documentada ({@code x-acesso} e {@code x-permissao}) e faz a requisição de verdade:
 *
 * <ul>
 *   <li>PERMISSAO: sem permissão, 403 ACESSO_NEGADO; com exatamente a permissão documentada, passa do filtro;
 *   <li>AUTENTICADA: qualquer sessão passa do filtro;
 *   <li>PUBLICA: sem sessão passa do filtro;
 *   <li>NEGADA: rota documentada que ninguém acessa é erro de configuração.
 * </ul>
 *
 * "Passa do filtro" = não é 401 nem 403 ACESSO_NEGADO/CSRF_INVALIDO; o resultado do controller (400, 404, 409...)
 * não importa aqui. Os ids do caminho não existem, então nada é alterado.
 */
@TestPropertySource(properties = {"springdoc.api-docs.enabled=true", "emconta.security.openapi-public=true"})
class PermissoesDocumentadasIntegrationTests extends ApiIntegracao {

    private static final Set<String> METODOS = Set.of("get", "post", "put", "patch", "delete");
    private static final Set<String> CODIGOS_DO_FILTRO = Set.of("ACESSO_NEGADO", "CSRF_INVALIDO", "NAO_AUTENTICADO");

    @Test
    void permissaoDocumentadaEAQueOFiltroExige() throws Exception {
        Navegador anonimo = new Navegador(mvc, json);
        JsonNode doc = json.readTree(anonimo.get("/v3/api-docs/interna").getContentAsString());
        Navegador semPermissao = comPermissoes();
        Map<String, Navegador> porPermissao = new HashMap<>();
        List<String> divergencias = new ArrayList<>();
        int conferidas = 0;

        for (Map.Entry<String, JsonNode> caminho : doc.get("paths").properties()) {
            String url = caminho.getKey().replaceAll("\\{[^/]+}", "999999999");
            for (Map.Entry<String, JsonNode> op : caminho.getValue().properties()) {
                if (!METODOS.contains(op.getKey())) {
                    continue;
                }
                String metodo = op.getKey();
                String rota = metodo.toUpperCase() + " " + caminho.getKey();
                String acesso = op.getValue().path("x-acesso").asString("");
                conferidas++;
                switch (acesso) {
                    case "PUBLICA" -> {
                        if (barradoPeloFiltro(chamar(new Navegador(mvc, json), metodo, url))) {
                            divergencias.add(rota + ": documentada pública, mas o filtro barrou sem sessão");
                        }
                    }
                    case "AUTENTICADA" -> {
                        if (barradoPeloFiltro(chamar(semPermissao, metodo, url))) {
                            divergencias.add(rota + ": documentada para qualquer sessão, mas o filtro barrou");
                        }
                    }
                    case "PERMISSAO" -> {
                        List<String> permissoes = new ArrayList<>();
                        op.getValue().path("x-permissao").forEach(p -> permissoes.add(p.asString()));
                        MockHttpServletResponse sem = chamar(semPermissao, metodo, url);
                        if (sem.getStatus() != 403 || !"ACESSO_NEGADO".equals(codigo(sem))) {
                            divergencias.add(rota + ": documentada com " + permissoes + ", mas sem permissão respondeu "
                                    + sem.getStatus());
                        }
                        String primeira = permissoes.getFirst();
                        Navegador com = porPermissao.computeIfAbsent(primeira, p -> comPermissoes(permissao(p)));
                        if (barradoPeloFiltro(chamar(com, metodo, url))) {
                            divergencias.add(
                                    rota + ": documentada com " + primeira + ", mas o filtro barrou quem a tem");
                        }
                    }
                    default -> divergencias.add(rota + ": exigência documentada '" + acesso + "'");
                }
            }
        }
        assertThat(conferidas).as("operações internas conferidas").isGreaterThan(200);
        assertThat(divergencias).as("documentação diferente do filtro").isEmpty();
    }

    private boolean barradoPeloFiltro(MockHttpServletResponse resposta) {
        if (resposta.getStatus() != 401 && resposta.getStatus() != 403) {
            return false;
        }
        return CODIGOS_DO_FILTRO.contains(codigo(resposta)) || resposta.getContentLength() == 0;
    }

    private MockHttpServletResponse chamar(Navegador navegador, String metodo, String url) {
        return switch (metodo) {
            case "get" -> navegador.get(url);
            case "post" -> navegador.post(url, Map.of());
            case "put" -> navegador.put(url, Map.of());
            case "patch" -> navegador.patch(url, Map.of());
            default -> navegador.delete(url);
        };
    }

    private static Permissao permissao(String autoridade) {
        return Arrays.stream(Permissao.values())
                .filter(p -> p.autoridade().equals(autoridade))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Permissão documentada inexistente: " + autoridade));
    }
}

package br.com.emconta.plataforma;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MapSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.yaml.snakeyaml.Yaml;

/**
 * Documentação OpenAPI em três grupos, cada um com o seu contrato versionado em {@code contract/}:
 *
 * <ul>
 *   <li>{@code interna}: o sistema da equipe (sessão por cookie + CSRF);
 *   <li>{@code cliente}: a API do app/portal do cliente (token Bearer);
 *   <li>{@code integracoes}: webhooks de entrada (WhatsApp e Devex), autenticados por assinatura.
 * </ul>
 *
 * <p>Em cada operação: a descrição com as regras de negócio (da anotação ou de {@code openapi/descricoes.yml}), a
 * permissão exigida (lida do resumo, onde fica entre parênteses), o {@code security} do grupo, as respostas de erro
 * que a operação pode devolver no formato {@code Problema} (Problem Details com {@code codigo}) e os exemplos de
 * {@code openapi/exemplos.yml}. Operação sem regra de negócio ganha {@code x-sem-descricao}, e o teste de contrato
 * falha.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiDocumentacao {

    static final String PROBLEMA = "Problema";
    private static final String PROBLEMA_JSON = "application/problem+json";

    /** Rotas da API do cliente sem token (mesma lista da cadeia de segurança do cliente). */
    static final Set<String> PUBLICAS_CLIENTE = Set.of(
            "POST /api/v1/cliente/auth/login",
            "POST /api/v1/cliente/auth/codigo",
            "POST /api/v1/cliente/auth/codigo/verificacao",
            "POST /api/v1/cliente/auth/refresh",
            "POST /api/v1/cliente/auth/logout",
            "POST /api/v1/cliente/auth/autocadastro",
            "POST /api/v1/cliente/auth/autocadastro/verificacao",
            "POST /api/v1/cliente/auth/autocadastro/conclusao",
            "POST /api/v1/cliente/auth/convites/consulta",
            "POST /api/v1/cliente/auth/convites/aceitacao",
            "GET /api/v1/cliente/termos");

    private static final String[] WEBHOOKS = {
        "/api/v1/integracoes/whatsapp/webhook", "/api/v1/integracoes/devex/webhook"
    };

    /** Permissão entre parênteses no fim do resumo (texto antigo): removida, a fonte é a regra do filtro. */
    private static final Pattern PERMISSAO_NO_RESUMO =
            Pattern.compile("\\s*\\((?:[^()]*[a-z-]+:[a-z-]+[^()]*|sessão válida)\\)\\s*$");

    enum Grupo {
        INTERNA("interna", "Em Conta API — sistema interno"),
        CLIENTE("cliente", "Em Conta API — app/portal do cliente"),
        INTEGRACOES("integracoes", "Em Conta API — webhooks de integração");

        final String nome;
        final String titulo;

        Grupo(String nome, String titulo) {
            this.nome = nome;
            this.titulo = titulo;
        }
    }

    @Bean
    GroupedOpenApi grupoInterna(ObjectProvider<ExigenciasDeAcesso> exigencias) {
        return GroupedOpenApi.builder()
                .group(Grupo.INTERNA.nome)
                .pathsToMatch("/api/**")
                .pathsToExclude("/api/v1/cliente/**", WEBHOOKS[0], WEBHOOKS[1])
                .addOpenApiCustomizer(completar(Grupo.INTERNA, exigencias::getIfAvailable))
                .build();
    }

    @Bean
    GroupedOpenApi grupoCliente() {
        return GroupedOpenApi.builder()
                .group(Grupo.CLIENTE.nome)
                .pathsToMatch("/api/v1/cliente/**")
                .addOpenApiCustomizer(completar(Grupo.CLIENTE, () -> null))
                .build();
    }

    @Bean
    GroupedOpenApi grupoIntegracoes() {
        return GroupedOpenApi.builder()
                .group(Grupo.INTEGRACOES.nome)
                .pathsToMatch(WEBHOOKS)
                .addOpenApiCustomizer(completar(Grupo.INTEGRACOES, () -> null))
                .build();
    }

    static OpenApiCustomizer completar(Grupo grupo, Supplier<ExigenciasDeAcesso> fonte) {
        Map<String, String> descricoes = carregar("openapi/descricoes.yml");
        Map<String, Object> exemplos = carregar("openapi/exemplos.yml");
        Map<String, Map<Object, String>> erros = carregar("openapi/erros.yml");
        return openApi -> {
            Info info = openApi.getInfo() == null ? new Info() : openApi.getInfo();
            openApi.info(
                    new Info().title(grupo.titulo).version(info.getVersion()).description(descricaoDoGrupo(grupo)));
            if (openApi.getComponents() == null) {
                openApi.components(new Components());
            }
            openApi.getComponents().addSchemas(PROBLEMA, problema());
            if (openApi.getPaths() == null) {
                return;
            }
            // Ordem estável dos caminhos: o contrato versionado não muda só pela ordem de registro.
            Map<String, PathItem> ordenados = new TreeMap<>(openApi.getPaths());
            openApi.getPaths().clear();
            ordenados.forEach(openApi.getPaths()::addPathItem);
            ordenados.forEach((caminho, item) -> item.readOperationsMap()
                    .forEach((metodo, operacao) -> completar(
                            grupo,
                            metodo.name() + " " + caminho,
                            metodo,
                            operacao,
                            exigencia(grupo, fonte.get(), metodo, caminho),
                            descricoes,
                            exemplos,
                            erros)));
            // Só as tags usadas neste grupo, em ordem de nome (a lista global vem em ordem instável).
            Set<String> usadas = new java.util.TreeSet<>();
            ordenados
                    .values()
                    .forEach(item -> item.readOperations().forEach(o -> {
                        if (o.getTags() != null) {
                            usadas.addAll(o.getTags());
                        }
                    }));
            if (openApi.getTags() != null) {
                openApi.setTags(openApi.getTags().stream()
                        .filter(t -> usadas.contains(t.getName()))
                        .sorted(java.util.Comparator.comparing(io.swagger.v3.oas.models.tags.Tag::getName))
                        .toList());
            }
        };
    }

    private static void completar(
            Grupo grupo,
            String rota,
            PathItem.HttpMethod metodo,
            Operation operacao,
            ExigenciasDeAcesso.Exigencia exigencia,
            Map<String, String> descricoes,
            Map<String, Object> exemplos,
            Map<String, Map<Object, String>> erros) {
        // Descrição: regras de negócio + permissão.
        String descricao = operacao.getDescription();
        if (descricao == null || descricao.isBlank()) {
            descricao = descricoes.get(operacao.getOperationId());
        }
        if (descricao == null || descricao.isBlank()) {
            operacao.addExtension("x-sem-descricao", true);
            descricao = "";
        }
        // O resumo não traz mais a permissão: a única fonte é a regra que o filtro aplica (RegrasAutorizacao).
        if (operacao.getSummary() != null) {
            operacao.setSummary(PERMISSAO_NO_RESUMO
                    .matcher(operacao.getSummary())
                    .replaceAll("")
                    .strip());
        }
        if (exigencia != null) {
            descricao = descricao.strip() + "\n\n" + acesso(exigencia);
            operacao.addExtension("x-acesso", exigencia.tipo().name());
            if (!exigencia.permissoes().isEmpty()) {
                operacao.addExtension("x-permissao", exigencia.permissoes());
            }
        }
        operacao.setDescription(descricao.strip());

        // Segurança do grupo.
        boolean publica = switch (grupo) {
            case INTERNA -> exigencia != null && exigencia.tipo() == ExigenciasDeAcesso.Tipo.PUBLICA;
            case CLIENTE -> PUBLICAS_CLIENTE.contains(rota);
            case INTEGRACOES -> true;
        };
        if (publica) {
            operacao.setSecurity(List.of());
        } else if (grupo == Grupo.CLIENTE) {
            operacao.setSecurity(List.of(new SecurityRequirement().addList(PlataformaConfiguration.BEARER_CLIENTE)));
        } else {
            SecurityRequirement requisito = new SecurityRequirement().addList(PlataformaConfiguration.SESSAO);
            if (metodo != PathItem.HttpMethod.GET) {
                requisito.addList(PlataformaConfiguration.CSRF);
            }
            operacao.setSecurity(List.of(requisito));
        }

        // Erros que a operação pode devolver, todos no formato Problema.
        ApiResponses respostas = operacao.getResponses() == null ? new ApiResponses() : operacao.getResponses();
        boolean temEntrada = operacao.getRequestBody() != null
                || (operacao.getParameters() != null
                        && !operacao.getParameters().isEmpty());
        if (temEntrada && grupo != Grupo.INTEGRACOES) {
            padrao(respostas, "400", "DADOS_INVALIDOS: corpo, parâmetro ou campo inválido (`campos` lista os campos)");
        }
        if (rota.contains("{") && grupo != Grupo.INTEGRACOES) {
            padrao(
                    respostas,
                    "404",
                    grupo == Grupo.CLIENTE
                            ? "Não encontrado entre os dados do associado ativo (inexistente ou de outro associado)"
                            : "Recurso do caminho inexistente (o `codigo` diz qual)");
        }
        if (!publica) {
            padrao(
                    respostas,
                    "401",
                    grupo == Grupo.CLIENTE
                            ? "NAO_AUTENTICADO ou TOKEN_INVALIDO: token ausente, expirado ou revogado"
                            : "NAO_AUTENTICADO, SESSAO_EXPIRADA ou SESSAO_ENCERRADA");
            if (grupo == Grupo.INTERNA) {
                padrao(
                        respostas,
                        "403",
                        metodo == PathItem.HttpMethod.GET
                                ? "ACESSO_NEGADO: sem a permissão exigida"
                                : "ACESSO_NEGADO (sem a permissão exigida) ou CSRF_INVALIDO");
            }
        }
        if (grupo == Grupo.CLIENTE) {
            acrescentar(
                    respostas,
                    "429",
                    "MUITAS_REQUISICOES ou MUITAS_TENTATIVAS: limite por IP ou por conta (Retry-After)");
            String caminho = rota.substring(rota.indexOf(' ') + 1);
            boolean semEstado = caminho.startsWith("/api/v1/cliente/auth/")
                    || caminho.startsWith("/api/v1/cliente/termos")
                    || caminho.equals("/api/v1/cliente/eu");
            if (!publica && !semEstado) {
                acrescentar(respostas, "403", "TERMOS_PENDENTES: termos vigentes ainda não aceitos");
                acrescentar(respostas, "409", "ASSOCIADO_NAO_SELECIONADO: sem associado ativo no token");
            }
        }
        // 409 e 422 documentados um a um (openapi/erros.yml) nas rotas do cliente, dos webhooks e de cobrança.
        Map<Object, String> especificos = erros.get(operacao.getOperationId());
        if (especificos != null) {
            especificos.forEach((codigo, texto) ->
                    respostas.addApiResponse(String.valueOf(codigo), new ApiResponse().description(texto)));
        }
        respostas.forEach((codigo, resposta) -> {
            if ((codigo.startsWith("4") || codigo.startsWith("5")) && grupo != Grupo.INTEGRACOES) {
                // Todo erro sai em Problem Details, mesmo de rota que devolve PDF ou texto no sucesso.
                resposta.setContent(new Content()
                        .addMediaType(
                                PROBLEMA_JSON,
                                new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEMA))));
            }
        });
        operacao.setResponses(respostas);

        aplicarExemplos(operacao, exemplos);
    }

    @SuppressWarnings("unchecked")
    private static void aplicarExemplos(Operation operacao, Map<String, Object> exemplos) {
        Object deste = exemplos.get(operacao.getOperationId());
        if (!(deste instanceof Map<?, ?> mapa)) {
            return;
        }
        Object entrada = mapa.get("requisicao");
        if (entrada != null
                && operacao.getRequestBody() != null
                && operacao.getRequestBody().getContent() != null) {
            operacao.getRequestBody().getContent().values().forEach(m -> m.setExample(entrada));
        }
        Object saida = mapa.get("resposta");
        if (saida != null && operacao.getResponses() != null) {
            operacao.getResponses().entrySet().stream()
                    .filter(e -> e.getKey().startsWith("2"))
                    .findFirst()
                    .map(Map.Entry::getValue)
                    .map(ApiResponse::getContent)
                    .ifPresent(c -> c.values().forEach(m -> m.setExample(saida)));
        }
        Object erro = mapa.get("erro");
        if (erro instanceof Map<?, ?> porCodigo && operacao.getResponses() != null) {
            ((Map<Object, Object>) porCodigo).forEach((codigo, exemplo) -> {
                ApiResponse r = operacao.getResponses().get(String.valueOf(codigo));
                if (r != null && r.getContent() != null) {
                    r.getContent().values().forEach(m -> m.setExample(exemplo));
                }
            });
        }
    }

    /** Soma o código ao que a operação já declara para o mesmo status (ex.: "CHAMADO_ENCERRADO; ..."). */
    private static void acrescentar(ApiResponses respostas, String codigo, String descricao) {
        ApiResponse existente = respostas.get(codigo);
        String marca = descricao.split(":")[0];
        if (existente == null) {
            respostas.addApiResponse(codigo, new ApiResponse().description(descricao));
        } else if (existente.getDescription() == null
                || !existente.getDescription().contains(marca)) {
            existente.setDescription(
                    (existente.getDescription() == null ? "" : existente.getDescription() + "; ") + descricao);
        }
    }

    private static void padrao(ApiResponses respostas, String codigo, String descricao) {
        if (!respostas.containsKey(codigo)) {
            respostas.addApiResponse(codigo, new ApiResponse().description(descricao));
        }
    }

    /** Exigência da rota interna (com as variáveis do caminho trocadas por um valor qualquer). */
    private static ExigenciasDeAcesso.Exigencia exigencia(
            Grupo grupo, ExigenciasDeAcesso fonte, PathItem.HttpMethod metodo, String caminho) {
        if (grupo != Grupo.INTERNA || fonte == null) {
            return null;
        }
        return fonte.para(metodo.name(), caminho.replaceAll("\\{[^/]+}", "1"));
    }

    static String acesso(ExigenciasDeAcesso.Exigencia exigencia) {
        return switch (exigencia.tipo()) {
            case PUBLICA -> "**Acesso:** público, sem sessão.";
            case AUTENTICADA -> "**Acesso:** qualquer sessão válida, sem permissão específica.";
            case PERMISSAO ->
                "**Permissão:** "
                        + String.join(
                                " ou ",
                                exigencia.permissoes().stream()
                                        .map(p -> "`" + p + "`")
                                        .toList())
                        + ".";
            case NEGADA -> "**Acesso:** negado a todos (rota sem regra de autorização).";
        };
    }

    private static Schema<?> problema() {
        Map<String, Schema> propriedades = new LinkedHashMap<>();
        propriedades.put("type", new StringSchema().example("about:blank"));
        propriedades.put("title", new StringSchema().example("Conflict"));
        propriedades.put("status", new IntegerSchema().example(409));
        propriedades.put("detail", new StringSchema().description("Mensagem para a pessoa, em português"));
        propriedades.put("instance", new StringSchema().description("Caminho da requisição"));
        propriedades.put(
                "codigo", new StringSchema().description("Código estável do erro (ex.: CONFLITO_CONCORRENTE)"));
        propriedades.put("campo", new StringSchema().description("Campo do erro, quando houver um só"));
        propriedades.put(
                "campos",
                new MapSchema()
                        .additionalProperties(new StringSchema())
                        .description("Campos inválidos na validação do corpo (sem ecoar os valores)"));
        ObjectSchema schema = new ObjectSchema();
        schema.setProperties(propriedades);
        schema.setRequired(List.of("status", "detail"));
        schema.setDescription("Erro no formato Problem Details (RFC 9457) com `codigo` estável. Toda resposta 4xx/5xx"
                + " da API usa este corpo (`application/problem+json`).");
        return schema;
    }

    private static String descricaoDoGrupo(Grupo grupo) {
        return switch (grupo) {
            case INTERNA ->
                "Sistema interno da equipe Em Conta. Autenticação por sessão no servidor (cookie"
                        + " `EMCONTA_SESSION`, aberto em `POST /api/v1/auth/login`) e token CSRF no cabeçalho `X-XSRF-TOKEN`"
                        + " (cookie `XSRF-TOKEN`, de `GET /api/v1/auth/csrf`) em todo método que altera dados. Cada rota exige"
                        + " uma permissão (perfil ADMINISTRADOR por padrão); a negação é o padrão. Erros em Problem Details"
                        + " (`Problema`) com `codigo` estável; edições com `versao` respondem 409 `CONFLITO_CONCORRENTE`"
                        + " quando outra pessoa salvou antes.";
            case CLIENTE ->
                "API do app/portal do cliente (PWA ou nativo). Token de acesso JWT de 10 minutos no"
                        + " cabeçalho `Authorization: Bearer`, renovado com o refresh token rotativo em"
                        + " `POST /api/v1/cliente/auth/refresh`; sem cookie e sem CSRF. Tudo é do associado ativo do token:"
                        + " id de outro associado responde 404. Sem os termos vigentes aceitos, as rotas de dados respondem"
                        + " 403 `TERMOS_PENDENTES`; sem associado ativo, 409 `ASSOCIADO_NAO_SELECIONADO`. Limite de"
                        + " requisições por conta e por IP (429 com `Retry-After`). Detalhes em docs/api-cliente.md.";
            case INTEGRACOES ->
                "Webhooks de entrada, chamados pelos provedores, sem sessão de usuário: cada evento é"
                        + " autenticado por assinatura sobre o corpo bruto, gravado antes do 200 e processado depois."
                        + " Reentregas idênticas são descartadas. Webhooks de saída para terceiros não existem.";
        };
    }

    @SuppressWarnings("unchecked")
    private static <T> Map<String, T> carregar(String recurso) {
        try (InputStream entrada = new ClassPathResource(recurso).getInputStream()) {
            Map<String, T> lido = new Yaml().load(entrada);
            return lido == null ? Map.of() : lido;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

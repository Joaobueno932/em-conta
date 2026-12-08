package br.com.emconta.portal;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Simula o app do cliente (PWA ou nativo) sobre o MockMvc: sem cookies e sem CSRF, com o token de acesso no
 * cabeçalho Authorization. Cada instância usa um IP próprio (os limites por IP de um teste não afetam outro).
 */
final class AppCliente {

    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    private final MockMvc mvc;
    private final JsonMapper json;
    private final String ip;
    String tokenAcesso;
    String refreshToken;

    AppCliente(MockMvc mvc, JsonMapper json) {
        this.mvc = mvc;
        this.json = json;
        int n = SEQUENCIA.incrementAndGet();
        this.ip = "172.%d.%d.%d".formatted(16 + ((n >> 16) & 15), (n >> 8) & 255, n & 255);
    }

    /** Guarda os tokens de uma resposta de sessão (login, convite, autocadastro, renovação). */
    JsonNode sessao(MockHttpServletResponse resposta) {
        JsonNode corpo = corpo(resposta);
        tokenAcesso = corpo.get("tokenAcesso").asString();
        refreshToken = corpo.get("refreshToken").asString();
        return corpo;
    }

    MockHttpServletResponse get(String url) {
        return executar(MockMvcRequestBuilders.get(url));
    }

    MockHttpServletResponse post(String url, Object corpo) {
        var builder = MockMvcRequestBuilders.post(url);
        if (corpo != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corpo));
        }
        return executar(builder);
    }

    MockHttpServletResponse multipart(String url, MockMultipartFile arquivo) {
        return executar(MockMvcRequestBuilders.multipart(url).file(arquivo));
    }

    /** Requisição com um cabeçalho Authorization escolhido pelo teste (ou nenhum, com null). */
    MockHttpServletResponse getCom(String url, String authorization) {
        var builder = MockMvcRequestBuilders.get(url);
        builder.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
        if (authorization != null) {
            builder.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        try {
            return mvc.perform(builder).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    JsonNode corpo(MockHttpServletResponse resposta) {
        try {
            return json.readTree(resposta.getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private MockHttpServletResponse executar(AbstractMockHttpServletRequestBuilder<?> builder) {
        builder.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
        if (tokenAcesso != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAcesso);
        }
        try {
            return mvc.perform(builder).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

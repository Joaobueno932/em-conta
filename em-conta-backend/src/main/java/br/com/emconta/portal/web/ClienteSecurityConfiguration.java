package br.com.emconta.portal.web;

import br.com.emconta.portal.nucleo.ContasCliente;
import br.com.emconta.portal.nucleo.LimiteRequisicoes;
import br.com.emconta.portal.nucleo.PortalProperties;
import br.com.emconta.portal.nucleo.TokensJwt;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Segurança da API do cliente ({@code /api/v1/cliente/**}), numa cadeia própria e anterior à da API interna.
 *
 * <ul>
 *   <li>Sem sessão, sem cookie e sem CSRF: o token de acesso vai no cabeçalho {@code Authorization: Bearer}, o
 *       que funciona igual em PWA e em app nativo. O cookie de sessão da API interna é ignorado aqui, e o token
 *       do cliente não vale em nenhuma rota interna (a outra cadeia nem o lê).
 *   <li>A cada requisição o {@link ClienteTokenFilter} confere conta e acesso no banco: revogação vale na hora.
 *   <li>Limite de requisições por IP (todas as rotas) e por conta (autenticadas), com 429 e {@code Retry-After}.
 *   <li>Negação por padrão: rota nova sem regra abaixo não é acessível.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class ClienteSecurityConfiguration {

    static final String PREFIXO = "/api/v1/cliente/";

    static final String[] PUBLICAS_POST = {
        PREFIXO + "auth/login",
        PREFIXO + "auth/codigo",
        PREFIXO + "auth/codigo/verificacao",
        PREFIXO + "auth/refresh",
        PREFIXO + "auth/logout",
        PREFIXO + "auth/autocadastro",
        PREFIXO + "auth/autocadastro/verificacao",
        PREFIXO + "auth/autocadastro/conclusao",
        PREFIXO + "auth/convites/consulta",
        PREFIXO + "auth/convites/aceitacao"
    };

    @Bean
    @Order(1)
    SecurityFilterChain clienteSecurityFilterChain(
            HttpSecurity http,
            JsonMapper json,
            TokensJwt tokens,
            ContasCliente contas,
            LimiteRequisicoes limite,
            PortalProperties propriedades) {
        http.securityMatcher(PREFIXO + "**");
        http.authorizeHttpRequests(auth -> {
            auth.requestMatchers(HttpMethod.POST, PUBLICAS_POST).permitAll();
            auth.requestMatchers(HttpMethod.GET, PREFIXO + "termos").permitAll();
            auth.requestMatchers(PREFIXO + "**").hasRole("CLIENTE");
            auth.anyRequest().denyAll();
        });
        http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        http.securityContext(c -> c.securityContextRepository(new RequestAttributeSecurityContextRepository()));
        http.csrf(AbstractHttpConfigurer::disable);
        http.formLogin(AbstractHttpConfigurer::disable);
        http.httpBasic(AbstractHttpConfigurer::disable);
        http.logout(AbstractHttpConfigurer::disable);
        http.rememberMe(AbstractHttpConfigurer::disable);
        http.requestCache(AbstractHttpConfigurer::disable);
        http.addFilterBefore(
                new ClienteTokenFilter(tokens, contas, limite, propriedades, json),
                AnonymousAuthenticationFilter.class);
        http.exceptionHandling(e -> e.authenticationEntryPoint((request, response, ex) -> escrever(
                        json,
                        request,
                        response,
                        HttpStatus.UNAUTHORIZED,
                        "NAO_AUTENTICADO",
                        "Entre para continuar (token de acesso ausente, inválido ou expirado)."))
                .accessDeniedHandler((request, response, ex) ->
                        escrever(json, request, response, HttpStatus.FORBIDDEN, "ACESSO_NEGADO", "Acesso negado.")));
        return http.build();
    }

    /** Problem Details no mesmo formato da API interna (com {@code codigo}). */
    static void escrever(
            JsonMapper json,
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String codigo,
            String detalhe)
            throws IOException {
        Map<String, Object> problema = new LinkedHashMap<>();
        problema.put("type", "about:blank");
        problema.put("title", status.getReasonPhrase());
        problema.put("status", status.value());
        problema.put("detail", detalhe);
        problema.put("instance", request.getRequestURI());
        problema.put("codigo", codigo);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problema);
    }
}

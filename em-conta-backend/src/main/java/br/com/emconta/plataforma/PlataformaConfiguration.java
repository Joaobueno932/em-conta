package br.com.emconta.plataforma;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PlataformaConfiguration {

    /** Sessão da API interna (cookie HttpOnly do Spring Session). */
    static final String SESSAO = "sessaoCookie";

    /** Token CSRF da API interna, exigido nos métodos que alteram dados. */
    static final String CSRF = "csrf";

    /** Token de acesso da API do cliente (JWT curto no cabeçalho Authorization). */
    static final String BEARER_CLIENTE = "bearerCliente";

    /**
     * Relógio técnico em UTC. Instantes ({@link java.time.Instant}) são gravados e trafegados em UTC;
     * datas de negócio (vencimento, competência) devem usar {@link java.time.LocalDate} explicitamente.
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    OpenAPI emContaOpenApi(ObjectProvider<BuildProperties> buildProperties) {
        BuildProperties build = buildProperties.getIfAvailable();
        return new OpenAPI()
                .info(new Info().title("Em Conta API").version(build != null ? build.getVersion() : "dev"))
                // Mesma origem do frontend: o contrato não fixa host.
                .servers(List.of(new Server().url("/")))
                .components(new Components()
                        .addSecuritySchemes(
                                SESSAO,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.COOKIE)
                                        .name("EMCONTA_SESSION")
                                        .description("Sessão da API interna, aberta em POST /api/v1/auth/login. Cookie"
                                                + " HttpOnly; expira após 30 minutos sem uso."))
                        .addSecuritySchemes(
                                CSRF,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .name("X-XSRF-TOKEN")
                                        .description("Valor do cookie XSRF-TOKEN (GET /api/v1/auth/csrf), exigido em"
                                                + " POST, PUT, PATCH e DELETE da API interna."))
                        .addSecuritySchemes(
                                BEARER_CLIENTE,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Token de acesso da API do cliente (10 minutos), obtido no login,"
                                                + " no código, no convite ou no autocadastro; renove com o refresh token"
                                                + " em POST /api/v1/cliente/auth/refresh.")));
    }
}

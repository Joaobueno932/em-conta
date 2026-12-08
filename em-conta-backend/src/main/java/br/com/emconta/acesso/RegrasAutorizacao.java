package br.com.emconta.acesso;

import br.com.emconta.plataforma.ExigenciasDeAcesso;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * As regras de autorização da API interna, gravadas no momento em que a {@link SecurityConfiguration} as aplica ao
 * filtro: a mesma chamada registra a regra no Spring Security e aqui, na mesma ordem. A documentação OpenAPI lê
 * daqui a permissão de cada operação, então não há como documentar uma coisa e o filtro cobrar outra.
 */
@Component
public class RegrasAutorizacao implements ExigenciasDeAcesso {

    record Regra(HttpMethod metodo, List<PathPattern> padroes, Exigencia exigencia) {}

    private static final PathPatternParser PARSER = PathPatternParser.defaultInstance;

    private final List<Regra> regras = new CopyOnWriteArrayList<>();

    @Override
    public Exigencia para(String metodo, String caminho) {
        PathContainer alvo = PathContainer.parsePath(caminho);
        for (Regra r : regras) {
            if ((r.metodo() == null || r.metodo().name().equalsIgnoreCase(metodo))
                    && r.padroes().stream().anyMatch(p -> p.matches(alvo))) {
                return r.exigencia();
            }
        }
        return new Exigencia(Tipo.NEGADA, List.of());
    }

    void limpar() {
        regras.clear();
    }

    /** Envolve o registro do Spring Security: cada regra aplicada também é gravada. */
    Gravador gravador(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        return new Gravador(auth);
    }

    final class Gravador {
        private final AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth;

        private Gravador(
                AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
            this.auth = auth;
        }

        Alvo requestMatchers(HttpMethod metodo, String... padroes) {
            return new Alvo(auth.requestMatchers(metodo, padroes), metodo, padroes);
        }

        Alvo requestMatchers(String... padroes) {
            return new Alvo(auth.requestMatchers(padroes), null, padroes);
        }
    }

    final class Alvo {
        private final AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizedUrl url;
        private final HttpMethod metodo;
        private final List<PathPattern> padroes;

        private Alvo(
                AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizedUrl url, HttpMethod metodo, String[] padroes) {
            this.url = url;
            this.metodo = metodo;
            this.padroes = Arrays.stream(padroes).map(PARSER::parse).toList();
        }

        void permitAll() {
            url.permitAll();
            gravar(Tipo.PUBLICA, List.of());
        }

        void authenticated() {
            url.authenticated();
            gravar(Tipo.AUTENTICADA, List.of());
        }

        void denyAll() {
            url.denyAll();
            gravar(Tipo.NEGADA, List.of());
        }

        void hasAuthority(String autoridade) {
            url.hasAuthority(autoridade);
            gravar(Tipo.PERMISSAO, List.of(autoridade));
        }

        void hasAnyAuthority(String... autoridades) {
            url.hasAnyAuthority(autoridades);
            gravar(Tipo.PERMISSAO, new ArrayList<>(List.of(autoridades)));
        }

        private void gravar(Tipo tipo, List<String> permissoes) {
            regras.add(new Regra(metodo, padroes, new Exigencia(tipo, List.copyOf(permissoes))));
        }
    }
}

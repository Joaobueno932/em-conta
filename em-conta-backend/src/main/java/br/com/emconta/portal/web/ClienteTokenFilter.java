package br.com.emconta.portal.web;

import br.com.emconta.portal.nucleo.ContasCliente;
import br.com.emconta.portal.nucleo.ContasCliente.ClienteAtual;
import br.com.emconta.portal.nucleo.LimiteRequisicoes;
import br.com.emconta.portal.nucleo.PortalProperties;
import br.com.emconta.portal.nucleo.Segredos;
import br.com.emconta.portal.nucleo.TokensJwt;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Filtro da API do cliente: limite por IP, validação do token de acesso (assinatura, emissor, validade), conferência
 * da conta e do acesso no banco, limite por conta e as travas de estado:
 *
 * <ul>
 *   <li>termos não aceitos na versão vigente: só autenticação, termos e "meus dados" ({@code TERMOS_PENDENTES});
 *   <li>sem associado ativo: só autenticação, termos e "meus dados" ({@code ASSOCIADO_NAO_SELECIONADO}).
 * </ul>
 *
 * <p>Token inválido nunca é registrado em log, nem o cabeçalho.
 */
class ClienteTokenFilter extends OncePerRequestFilter {

    static final String AUTORIDADE = "ROLE_CLIENTE";

    private final TokensJwt tokens;
    private final ContasCliente contas;
    private final LimiteRequisicoes limite;
    private final PortalProperties propriedades;
    private final JsonMapper json;

    ClienteTokenFilter(
            TokensJwt tokens,
            ContasCliente contas,
            LimiteRequisicoes limite,
            PortalProperties propriedades,
            JsonMapper json) {
        this.tokens = tokens;
        this.contas = contas;
        this.limite = limite;
        this.propriedades = propriedades;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<Duration> porIp = limite.consumir(
                "ip:" + Segredos.sha256(request.getRemoteAddr()),
                propriedades.requisicoes().porIp());
        if (porIp.isPresent()) {
            muitas(request, response, porIp.get());
            return;
        }
        String caminho =
                request.getRequestURI().substring(request.getContextPath().length());
        String cabecalho = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (publica(request.getMethod(), caminho)
                || cabecalho == null
                || !cabecalho.regionMatches(true, 0, "Bearer ", 0, 7)) {
            chain.doFilter(request, response); // rotas públicas seguem; as demais caem no 401 da cadeia
            return;
        }
        Optional<ClienteAtual> atual =
                tokens.validar(cabecalho.substring(7).strip()).flatMap(contas::conferir);
        if (atual.isEmpty()) {
            ClienteSecurityConfiguration.escrever(
                    json,
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "TOKEN_INVALIDO",
                    "Token de acesso inválido, expirado ou revogado. Renove a sessão ou entre de novo.");
            return;
        }
        ClienteAtual cliente = atual.get();
        Optional<Duration> porConta = limite.consumir(
                "conta:" + cliente.contaId(), propriedades.requisicoes().porConta());
        if (porConta.isPresent()) {
            muitas(request, response, porConta.get());
            return;
        }
        if (!liberadaSemEstado(caminho)) {
            if (cliente.termosPendentes()) {
                ClienteSecurityConfiguration.escrever(
                        json,
                        request,
                        response,
                        HttpStatus.FORBIDDEN,
                        "TERMOS_PENDENTES",
                        "Aceite os termos de uso e a política de privacidade vigentes para continuar.");
                return;
            }
            if (cliente.associadoId() == null) {
                ClienteSecurityConfiguration.escrever(
                        json,
                        request,
                        response,
                        HttpStatus.CONFLICT,
                        "ASSOCIADO_NAO_SELECIONADO",
                        "Escolha o associado que você quer acompanhar.");
                return;
            }
        }
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        cliente, null, List.of(new SimpleGrantedAuthority(AUTORIDADE))));
        chain.doFilter(request, response);
    }

    /** Rotas públicas: o token, se vier, é ignorado (ex.: renovar com o token de acesso já expirado). */
    static boolean publica(String metodo, String caminho) {
        if ("GET".equals(metodo)) {
            return caminho.equals(ClienteSecurityConfiguration.PREFIXO + "termos");
        }
        return "POST".equals(metodo)
                && java.util.Arrays.asList(ClienteSecurityConfiguration.PUBLICAS_POST)
                        .contains(caminho);
    }

    /** Rotas que valem com termos pendentes ou sem associado ativo. */
    static boolean liberadaSemEstado(String caminho) {
        return caminho.startsWith(ClienteSecurityConfiguration.PREFIXO + "auth/")
                || caminho.startsWith(ClienteSecurityConfiguration.PREFIXO + "termos")
                || caminho.equals(ClienteSecurityConfiguration.PREFIXO + "eu");
    }

    private void muitas(HttpServletRequest request, HttpServletResponse response, Duration espera) throws IOException {
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, espera.toSeconds())));
        ClienteSecurityConfiguration.escrever(
                json,
                request,
                response,
                HttpStatus.TOO_MANY_REQUESTS,
                "MUITAS_REQUISICOES",
                "Muitas requisições em pouco tempo. Aguarde e tente de novo.");
    }
}

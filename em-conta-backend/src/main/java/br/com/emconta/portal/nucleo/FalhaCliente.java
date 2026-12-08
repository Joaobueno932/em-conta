package br.com.emconta.portal.nucleo;

import java.time.Duration;
import org.springframework.http.HttpStatus;

/** Falha esperada da API do cliente, convertida em Problem Details com {@code codigo} estável. */
public class FalhaCliente extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    private final String campo;
    private final Duration tenteEm;

    FalhaCliente(HttpStatus status, String codigo, String campo, String mensagem, Duration tenteEm) {
        super(mensagem, null, false, false);
        this.status = status;
        this.codigo = codigo;
        this.campo = campo;
        this.tenteEm = tenteEm;
    }

    public static FalhaCliente naoEncontrado(String codigo, String mensagem) {
        return new FalhaCliente(HttpStatus.NOT_FOUND, codigo, null, mensagem, null);
    }

    public static FalhaCliente conflito(String codigo, String mensagem) {
        return new FalhaCliente(HttpStatus.CONFLICT, codigo, null, mensagem, null);
    }

    public static FalhaCliente campoInvalido(String campo, String mensagem) {
        return new FalhaCliente(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", campo, mensagem, null);
    }

    public static FalhaCliente proibido(String codigo, String mensagem) {
        return new FalhaCliente(HttpStatus.FORBIDDEN, codigo, null, mensagem, null);
    }

    public static FalhaCliente naoAutenticado(String codigo, String mensagem) {
        return new FalhaCliente(HttpStatus.UNAUTHORIZED, codigo, null, mensagem, null);
    }

    public static FalhaCliente indisponivel(String codigo, String mensagem) {
        return new FalhaCliente(HttpStatus.SERVICE_UNAVAILABLE, codigo, null, mensagem, null);
    }

    /** 429 com o tempo até a próxima tentativa ({@code Retry-After}). */
    public static FalhaCliente muitasTentativas(Duration tenteEm) {
        return new FalhaCliente(
                HttpStatus.TOO_MANY_REQUESTS,
                "MUITAS_TENTATIVAS",
                null,
                "Muitas tentativas. Aguarde um pouco e tente de novo.",
                tenteEm);
    }

    public HttpStatus status() {
        return status;
    }

    public String codigo() {
        return codigo;
    }

    public String campo() {
        return campo;
    }

    public Duration tenteEm() {
        return tenteEm;
    }
}

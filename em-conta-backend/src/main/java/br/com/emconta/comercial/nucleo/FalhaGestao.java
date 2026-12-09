package br.com.emconta.comercial.nucleo;

import org.springframework.http.HttpStatus;

/** Falha esperada de metas e comissões, convertida em Problem Details com {@code codigo} estável. */
public class FalhaGestao extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    private final String campo;

    FalhaGestao(HttpStatus status, String codigo, String campo, String mensagem) {
        super(mensagem, null, false, false);
        this.status = status;
        this.codigo = codigo;
        this.campo = campo;
    }

    static FalhaGestao campo(String campo, String mensagem) {
        return new FalhaGestao(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", campo, mensagem);
    }

    static FalhaGestao conflito(String codigo, String mensagem) {
        return new FalhaGestao(HttpStatus.CONFLICT, codigo, null, mensagem);
    }

    static FalhaGestao naoEncontrado(String codigo, String mensagem) {
        return new FalhaGestao(HttpStatus.NOT_FOUND, codigo, null, mensagem);
    }

    static FalhaGestao concorrente() {
        return conflito(
                "CONFLITO_CONCORRENTE", "Outra pessoa alterou este registro antes. Recarregue e tente de novo.");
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
}

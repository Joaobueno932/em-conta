package br.com.emconta.contratos.nucleo;

import java.util.Map;
import org.springframework.http.HttpStatus;

/** Falha esperada de contratos, em Problem Details com {@code codigo} estável. */
public class FalhaContrato extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    private final String campo;

    FalhaContrato(HttpStatus status, String codigo, String campo, String mensagem) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
        this.campo = campo;
    }

    static FalhaContrato campoInvalido(String campo, String mensagem) {
        return new FalhaContrato(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", campo, mensagem);
    }

    static FalhaContrato naoEncontrado(String codigo, String mensagem) {
        return new FalhaContrato(HttpStatus.NOT_FOUND, codigo, null, mensagem);
    }

    static FalhaContrato conflito(String codigo, String mensagem) {
        return new FalhaContrato(HttpStatus.CONFLICT, codigo, null, mensagem);
    }

    static FalhaContrato regra(String codigo, String mensagem) {
        return new FalhaContrato(HttpStatus.UNPROCESSABLE_CONTENT, codigo, null, mensagem);
    }

    static FalhaContrato conflitoConcorrente() {
        return conflito("CONFLITO_CONCORRENTE", "O contrato mudou desde que foi aberto. Recarregue e tente de novo.");
    }

    public HttpStatus status() {
        return status;
    }

    public String codigo() {
        return codigo;
    }

    public Map<String, String> campos() {
        return campo == null ? null : Map.of(campo, getMessage());
    }
}

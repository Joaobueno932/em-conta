package br.com.emconta.documentos.nucleo;

import java.util.Map;
import org.springframework.http.HttpStatus;

/** Falha esperada dos modelos de documento, convertida em Problem Details com {@code codigo} estável. */
public class FalhaDocumento extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    private final String campo;
    private final Map<String, Object> extras;

    FalhaDocumento(HttpStatus status, String codigo, String campo, String mensagem, Map<String, Object> extras) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
        this.campo = campo;
        this.extras = extras == null ? Map.of() : Map.copyOf(extras);
    }

    static FalhaDocumento campoInvalido(String campo, String mensagem) {
        return new FalhaDocumento(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", campo, mensagem, null);
    }

    static FalhaDocumento naoEncontrado(String codigo, String mensagem) {
        return new FalhaDocumento(HttpStatus.NOT_FOUND, codigo, null, mensagem, null);
    }

    static FalhaDocumento conflito(String codigo, String mensagem) {
        return new FalhaDocumento(HttpStatus.CONFLICT, codigo, null, mensagem, null);
    }

    static FalhaDocumento regraViolada(String codigo, String mensagem, Map<String, Object> extras) {
        return new FalhaDocumento(HttpStatus.UNPROCESSABLE_CONTENT, codigo, null, mensagem, extras);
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

    public Map<String, Object> extras() {
        return extras;
    }
}

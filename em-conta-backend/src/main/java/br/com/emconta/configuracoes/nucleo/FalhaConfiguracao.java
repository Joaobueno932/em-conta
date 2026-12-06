package br.com.emconta.configuracoes.nucleo;

import org.springframework.http.HttpStatus;

/**
 * Falha esperada das configurações, convertida em Problem Details com {@code codigo} estável e, quando houver, o
 * campo. Mensagens nunca repetem o valor informado.
 */
public class FalhaConfiguracao extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    private final String campo;

    FalhaConfiguracao(HttpStatus status, String codigo, String campo, String mensagem) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
        this.campo = campo;
    }

    static FalhaConfiguracao campoInvalido(String campo, String mensagem) {
        return new FalhaConfiguracao(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", campo, mensagem);
    }

    static FalhaConfiguracao conflitoConcorrente() {
        return new FalhaConfiguracao(
                HttpStatus.CONFLICT,
                "CONFLITO_CONCORRENTE",
                null,
                "Os dados foram alterados por outra pessoa. Recarregue e tente novamente.");
    }

    static FalhaConfiguracao naoEncontrado(String codigo, String mensagem) {
        return new FalhaConfiguracao(HttpStatus.NOT_FOUND, codigo, null, mensagem);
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

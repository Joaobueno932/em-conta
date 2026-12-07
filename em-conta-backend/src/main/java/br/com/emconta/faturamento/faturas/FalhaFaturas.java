package br.com.emconta.faturamento.faturas;

import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Falha esperada da importação e do registro de faturas, convertida em Problem Details com
 * {@code codigo} estável. {@link #campos()} traz campo → mensagem; {@link #extras()} leva dados para a
 * interface decidir (ex.: a fatura já registrada que impediu o registro). Mensagens nunca repetem o
 * conteúdo do documento.
 */
public class FalhaFaturas extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    private final Map<String, String> campos;
    private final Map<String, Object> extras;

    FalhaFaturas(
            HttpStatus status, String codigo, String mensagem, Map<String, String> campos, Map<String, Object> extras) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
        this.campos = campos == null ? Map.of() : Map.copyOf(campos);
        this.extras = extras == null ? Map.of() : Map.copyOf(extras);
    }

    /** Para as cobranças, que usam o mesmo formato de falha. */
    public static FalhaFaturas de(HttpStatus status, String codigo, String mensagem, Map<String, Object> extras) {
        return new FalhaFaturas(status, codigo, mensagem, null, extras);
    }

    public static FalhaFaturas camposInvalidos(Map<String, String> campos) {
        String mensagem = campos.size() == 1 ? campos.values().iterator().next() : "Corrija os campos indicados.";
        return new FalhaFaturas(HttpStatus.BAD_REQUEST, "DADOS_INVALIDOS", mensagem, campos, null);
    }

    static FalhaFaturas arquivoInvalido(String mensagem) {
        return new FalhaFaturas(
                HttpStatus.BAD_REQUEST, "ARQUIVO_INVALIDO", mensagem, Map.of("arquivo", mensagem), null);
    }

    static FalhaFaturas arquivoMuitoGrande(String mensagem) {
        return new FalhaFaturas(
                HttpStatus.CONTENT_TOO_LARGE, "ARQUIVO_MUITO_GRANDE", mensagem, Map.of("arquivo", mensagem), null);
    }

    public static FalhaFaturas naoEncontrado(String codigo, String mensagem) {
        return new FalhaFaturas(HttpStatus.NOT_FOUND, codigo, mensagem, null, null);
    }

    public static FalhaFaturas conflito(String codigo, String mensagem, Map<String, Object> extras) {
        return new FalhaFaturas(HttpStatus.CONFLICT, codigo, mensagem, null, extras);
    }

    static FalhaFaturas conflitoConcorrente() {
        return conflito(
                "CONFLITO_CONCORRENTE",
                "A importação foi alterada por outra operação. Recarregue e confira de novo.",
                null);
    }

    static FalhaFaturas indisponivel(String codigo, String mensagem) {
        return new FalhaFaturas(HttpStatus.SERVICE_UNAVAILABLE, codigo, mensagem, null, null);
    }

    public HttpStatus status() {
        return status;
    }

    public String codigo() {
        return codigo;
    }

    public Map<String, String> campos() {
        return campos;
    }

    public Map<String, Object> extras() {
        return extras;
    }
}

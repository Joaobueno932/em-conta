package br.com.emconta.faturamento.web;

import br.com.emconta.faturamento.faturas.FalhaFaturas;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Falhas de faturas em Problem Details com {@code codigo} estável, {@code campos} (campo → mensagem)
 * quando a falha é de campos e dados extras para a interface (ex.: a fatura existente no conflito).
 * Nunca expõe SQL nem conteúdo do documento.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class FaturasExceptionHandler {

    @ExceptionHandler(FalhaFaturas.class)
    ResponseEntity<ProblemDetail> falha(FalhaFaturas falha, HttpServletRequest request) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(falha.status(), falha.getMessage());
        problema.setInstance(URI.create(request.getRequestURI()));
        problema.setProperty("codigo", falha.codigo());
        if (!falha.campos().isEmpty()) {
            problema.setProperty("campos", falha.campos());
        }
        falha.extras().forEach(problema::setProperty);
        return ResponseEntity.status(falha.status())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problema);
    }
}

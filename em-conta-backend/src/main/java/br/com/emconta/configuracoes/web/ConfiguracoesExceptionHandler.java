package br.com.emconta.configuracoes.web;

import br.com.emconta.configuracoes.nucleo.FalhaConfiguracao;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Falhas das configurações em Problem Details com {@code codigo} e, quando houver, {@code campos}. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ConfiguracoesExceptionHandler {

    @ExceptionHandler(FalhaConfiguracao.class)
    ResponseEntity<ProblemDetail> falha(FalhaConfiguracao falha, HttpServletRequest request) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(falha.status(), falha.getMessage());
        problema.setInstance(URI.create(request.getRequestURI()));
        problema.setProperty("codigo", falha.codigo());
        if (falha.campo() != null) {
            problema.setProperty("campos", Map.of(falha.campo(), falha.getMessage()));
        }
        return ResponseEntity.status(falha.status())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problema);
    }
}

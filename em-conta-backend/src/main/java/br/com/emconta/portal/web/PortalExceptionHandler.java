package br.com.emconta.portal.web;

import br.com.emconta.portal.nucleo.FalhaCliente;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class PortalExceptionHandler {

    @ExceptionHandler(FalhaCliente.class)
    ResponseEntity<ProblemDetail> falha(FalhaCliente falha, HttpServletRequest request) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(falha.status(), falha.getMessage());
        problema.setInstance(URI.create(request.getRequestURI()));
        problema.setProperty("codigo", falha.codigo());
        if (falha.campo() != null) {
            problema.setProperty("campo", falha.campo());
        }
        ResponseEntity.BodyBuilder resposta = ResponseEntity.status(falha.status());
        if (falha.tenteEm() != null) {
            resposta.header(
                    HttpHeaders.RETRY_AFTER,
                    Long.toString(Math.max(1, falha.tenteEm().toSeconds())));
        }
        return resposta.body(problema);
    }
}

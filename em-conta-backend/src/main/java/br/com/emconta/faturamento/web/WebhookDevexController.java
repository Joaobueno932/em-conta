package br.com.emconta.faturamento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.faturamento.cobrancas.ValidadorAssinaturaDevex;
import br.com.emconta.faturamento.cobrancas.WebhookDevex;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook da Devex (AppTrigger) e o acompanhamento dos eventos recebidos. O webhook é público (só esta rota),
 * guarda o corpo bruto antes do 200 e processa depois; a assinatura passa por {@link ValidadorAssinaturaDevex},
 * desligado até a Devex definir o esquema. Fora do contrato OpenAPI (o contrato é da Devex).
 */
@RestController
@Tag(name = "Integração Devex", description = "Eventos recebidos da Solução 360")
class WebhookDevexController {

    private static final Logger log = LoggerFactory.getLogger(WebhookDevexController.class);
    private static final int TAMANHO_MAXIMO = 1024 * 1024;

    private final WebhookDevex webhook;
    private final ValidadorAssinaturaDevex assinatura;

    WebhookDevexController(WebhookDevex webhook, ValidadorAssinaturaDevex assinatura) {
        this.webhook = webhook;
        this.assinatura = assinatura;
    }

    @Hidden
    @PostMapping(path = "/api/v1/integracoes/devex/webhook", consumes = MediaType.ALL_VALUE)
    ResponseEntity<Void> receber(
            @RequestBody(required = false) byte[] corpo, @RequestHeader Map<String, String> cabecalhos) {
        if (corpo == null || corpo.length == 0 || corpo.length > TAMANHO_MAXIMO) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        if (assinatura.ativo() && !assinatura.valida(corpo, cabecalhos)) {
            log.warn("Devex: evento do webhook com assinatura inválida recusado");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        WebhookDevex.Recebido recebido = webhook.receber(corpo);
        if (!recebido.repetido()) {
            webhook.processarAssincrono(recebido.id());
        }
        return ResponseEntity.ok().build();
    }

    @Schema(name = "EventoDevex")
    record EventoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"RECEBIDO", "PROCESSADO", "IGNORADO", "FALHA"})
            String situacao,

            @Schema(requiredMode = REQUIRED) int tentativas,
            String erro,
            @Schema(requiredMode = REQUIRED) Instant recebidoEm,
            Instant processadoEm) {}

    @GetMapping(path = "/api/v1/integracoes/devex/eventos", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "listarEventosDevex",
            summary = "Eventos recebidos no webhook, sem o corpo (cobrancas:emitir)")
    List<EventoResponse> eventos(@RequestParam(required = false) String situacao) {
        return webhook.recentes(situacao).stream()
                .map(e -> new EventoResponse(
                        e.id(), e.situacao(), e.tentativas(), e.erro(), e.recebidoEm(), e.processadoEm()))
                .toList();
    }

    @PostMapping(
            path = "/api/v1/integracoes/devex/eventos/{id}/reprocessamento",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "reprocessarEventoDevex",
            summary = "Processa de novo um evento guardado (cobrancas:emitir)")
    Map<String, String> reprocessar(@PathVariable long id) {
        return Map.of("situacao", webhook.processar(id));
    }
}

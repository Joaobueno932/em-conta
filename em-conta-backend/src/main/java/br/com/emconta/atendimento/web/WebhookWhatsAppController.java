package br.com.emconta.atendimento.web;

import br.com.emconta.atendimento.nucleo.Recebimento;
import br.com.emconta.integracoes.WhatsAppCloud;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook da WhatsApp Cloud API. Público (a Meta não tem sessão), mas cada evento é autenticado pela
 * assinatura {@code X-Hub-Signature-256} calculada sobre o corpo bruto com o App Secret; a verificação
 * inicial usa o verify token, que é outro segredo. Sem canal configurado, tudo é recusado.
 *
 * <p>Depois da assinatura, só a parte do número e da WABA configurados é gravada na caixa de entrada,
 * antes do 200; o restante é descartado sem persistir conteúdo. O processamento é assíncrono.
 * Documentado no grupo "integracoes" do OpenAPI; o formato do corpo é o da Meta.
 */
@Tag(name = "Webhook WhatsApp", description = "Eventos da WhatsApp Cloud API (Meta)")
@RestController
@RequestMapping("/api/v1/integracoes/whatsapp/webhook")
class WebhookWhatsAppController {

    private static final Logger log = LoggerFactory.getLogger(WebhookWhatsAppController.class);
    /** A Meta documenta payloads de até 3 MB. */
    private static final int TAMANHO_MAXIMO = 3 * 1024 * 1024;

    private final WhatsAppCloud canal;
    private final Recebimento recebimento;

    WebhookWhatsAppController(WhatsAppCloud canal, Recebimento recebimento) {
        this.canal = canal;
        this.recebimento = recebimento;
    }

    @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
    @Operation(
            operationId = "verificarWebhookWhatsApp",
            summary = "Verificação do webhook pela Meta",
            description = """
                    Handshake de inscrição do webhook na Meta: com `hub.mode=subscribe` e o verify token configurado                     (`WHATSAPP_VERIFY_TOKEN`), devolve o `hub.challenge` em texto. Qualquer outro valor, ou canal não                     configurado, recebe 403. Sem sessão de usuário.""")
    @ApiResponse(responseCode = "200", description = "Desafio devolvido em texto")
    @ApiResponse(responseCode = "403", description = "Verify token incorreto ou canal não configurado")
    ResponseEntity<String> verificar(
            @RequestParam(name = "hub.mode", required = false) String modo,
            @RequestParam(name = "hub.verify_token", required = false) String token,
            @RequestParam(name = "hub.challenge", required = false) String desafio) {
        return canal.desafio(modo, token, desafio)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.FORBIDDEN).build());
    }

    @PostMapping(consumes = MediaType.ALL_VALUE)
    @Operation(operationId = "receberWebhookWhatsApp", summary = "Eventos da WhatsApp Cloud API", description = """
                    Mensagens recebidas e situações de envio enviadas pela Meta. Sem sessão de usuário: cada evento é                     autenticado pela assinatura `X-Hub-Signature-256` (HMAC-SHA256 do corpo bruto com o App Secret,                     `sha256=<hex>`); assinatura ausente ou errada recebe 401. Depois da assinatura, só o que é do número                     e da WABA configurados é gravado na caixa de entrada antes do 200; o processamento é assíncrono e                     reentregas idênticas são descartadas pelo hash do corpo. Corpo de até 3 MB.""")
    @ApiResponse(responseCode = "200", description = "Evento aceito (gravado ou descartado sem persistir)")
    @ApiResponse(responseCode = "400", description = "Corpo vazio ou acima de 3 MB")
    @ApiResponse(responseCode = "401", description = "Assinatura X-Hub-Signature-256 ausente ou inválida")
    @ApiResponse(responseCode = "503", description = "Canal WhatsApp não configurado")
    ResponseEntity<Void> receber(
            @RequestBody(required = false) byte[] corpo,
            @Parameter(description = "sha256=<HMAC-SHA256 hexadecimal do corpo com o App Secret>")
                    @RequestHeader(name = "X-Hub-Signature-256", required = false)
                    String assinatura) {
        if (!canal.configurado()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        if (corpo == null || corpo.length == 0 || corpo.length > TAMANHO_MAXIMO) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        if (!canal.assinaturaValida(corpo, assinatura)) {
            log.warn("WhatsApp: evento do webhook com assinatura inválida recusado");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        // Só depois da assinatura: o que não é deste número e desta WABA não é gravado. Responde 200
        // mesmo assim, para a Meta não reentregar o que nunca será aceito.
        WhatsAppCloud.Recorte recorte = canal.recortar(corpo);
        if (recorte.descartadas() > 0) {
            log.info(
                    "WhatsApp: {} mudança(s) fora do número ou da WABA descartada(s) sem gravar",
                    recorte.descartadas());
        }
        if (recorte.corpo() != null) {
            recebimento.registrar(recorte.corpo());
        }
        return ResponseEntity.ok().build();
    }
}

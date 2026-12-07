package br.com.emconta.notificacoes.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.notificacoes.TipoNotificacao;
import br.com.emconta.notificacoes.nucleo.Notificacoes;
import br.com.emconta.notificacoes.nucleo.Notificacoes.Notificacao;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Notificações do usuário da sessão: lista, contador e leitura. Qualquer sessão válida, só as próprias. */
@RestController
@RequestMapping(path = "/api/v1/notificacoes", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Notificações", description = "Avisos no sistema (sino)")
class NotificacoesController {

    @Schema(name = "Notificacao")
    record NotificacaoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "ATENDIMENTO_TRANSFERIDO")
            String tipo,

            @Schema(requiredMode = REQUIRED) String titulo,
            String detalhe,

            @Schema(description = "Registro de origem (ex.: ATENDIMENTO); ausente quando não há")
            String referenciaTipo,

            Long referenciaId,
            @Schema(requiredMode = REQUIRED) Instant criadaEm,
            @Schema(description = "Ausente: não lida") Instant lidaEm) {

        static NotificacaoResponse de(Notificacao n) {
            return new NotificacaoResponse(
                    n.id(),
                    n.tipo(),
                    n.titulo(),
                    n.detalhe(),
                    n.referenciaTipo(),
                    n.referenciaId(),
                    n.criadaEm(),
                    n.lidaEm());
        }
    }

    @Schema(name = "PaginaNotificacoes")
    record PaginaResponse(
            @Schema(requiredMode = REQUIRED) List<NotificacaoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas,

            @Schema(requiredMode = REQUIRED, description = "Não lidas no total, independente do filtro")
            long naoLidas) {}

    @Schema(name = "PreferenciaNotificacao")
    record PreferenciaResponse(
            @Schema(requiredMode = REQUIRED) TipoNotificacao tipo,
            @Schema(requiredMode = REQUIRED) String rotulo,
            @Schema(requiredMode = REQUIRED) boolean ativa,

            @Schema(requiredMode = REQUIRED, description = "Menção e atribuição: não podem ser desligadas")
            boolean obrigatoria) {}

    @Schema(name = "PreferenciaNotificacaoRequest")
    record PreferenciaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Boolean ativa) {}

    private final Notificacoes notificacoes;
    private final Autoria autoria;

    NotificacoesController(Notificacoes notificacoes, Autoria autoria) {
        this.notificacoes = notificacoes;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(operationId = "listarNotificacoes", summary = "Notificações da sessão, da mais recente; com o contador")
    PaginaResponse listar(
            @RequestParam(defaultValue = "false") boolean naoLidas,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int tamanho) {
        long usuario = autoria.usuarioAtual();
        Page<Notificacao> page = notificacoes.listar(usuario, naoLidas, pagina, tamanho);
        return new PaginaResponse(
                page.getContent().stream().map(NotificacaoResponse::de).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                notificacoes.naoLidas(usuario));
    }

    @PostMapping("/{id}/leitura")
    @Operation(operationId = "lerNotificacao", summary = "Marca uma notificação como lida (repetir não muda a data)")
    @ApiResponse(responseCode = "204", description = "Lida")
    @ApiResponse(responseCode = "404", description = "Inexistente ou de outra pessoa")
    ResponseEntity<Void> ler(@PathVariable long id) {
        return notificacoes.marcarLida(autoria.usuarioAtual(), id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @GetMapping("/preferencias")
    @Operation(operationId = "listarPreferenciasNotificacao", summary = "Tipos de notificação ligados para a sessão")
    List<PreferenciaResponse> preferencias() {
        return notificacoes.preferencias(autoria.usuarioAtual()).stream()
                .map(p -> new PreferenciaResponse(
                        p.tipo(), p.tipo().rotulo(), p.ativa(), p.tipo().obrigatoria()))
                .toList();
    }

    @PutMapping(path = "/preferencias/{tipo}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "definirPreferenciaNotificacao",
            summary = "Liga ou desliga um tipo de notificação para a sessão; os obrigatórios não desligam")
    @ApiResponse(responseCode = "422", description = "NOTIFICACAO_OBRIGATORIA")
    ResponseEntity<?> definirPreferencia(
            @PathVariable TipoNotificacao tipo, @Valid @RequestBody PreferenciaRequest corpo) {
        if (!notificacoes.definirPreferencia(autoria.usuarioAtual(), tipo, corpo.ativa())) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(
                    HttpStatus.UNPROCESSABLE_CONTENT, "Menções e atribuições sempre notificam.");
            problema.setProperty("codigo", "NOTIFICACAO_OBRIGATORIA");
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(problema);
        }
        return ResponseEntity.ok(preferencias());
    }

    @PostMapping("/leitura")
    @Operation(operationId = "lerTodasNotificacoes", summary = "Marca todas as notificações da sessão como lidas")
    @ApiResponse(responseCode = "204", description = "Lidas")
    ResponseEntity<Void> lerTodas() {
        notificacoes.marcarTodas(autoria.usuarioAtual());
        return ResponseEntity.noContent().build();
    }
}

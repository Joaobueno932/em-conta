package br.com.emconta.faturamento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.faturamento.cobrancas.RevisaoFinanceira;
import br.com.emconta.faturamento.cobrancas.RevisaoFinanceira.Tipo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Relatório de revisão do administrador: cancelamentos de cobrança, mudanças de vencimento e baixas manuais do GDASH
 * ({@code auditoria:consultar-financeiro}).
 */
@RestController
@RequestMapping(path = "/api/v1/auditoria/financeiro", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Revisão financeira", description = "Ações financeiras feitas por pessoas, para revisão do administrador")
class RevisaoFinanceiraController {

    private final RevisaoFinanceira revisao;
    private final Autoria autoria;

    RevisaoFinanceiraController(RevisaoFinanceira revisao, Autoria autoria) {
        this.revisao = revisao;
        this.autoria = autoria;
    }

    @Schema(name = "AutorRevisaoFinanceira")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "RegistroRevisaoFinanceira")
    record RegistroResponse(
            @Schema(requiredMode = REQUIRED) Tipo tipo,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse autor,
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,

            @Schema(requiredMode = REQUIRED, description = "Código da cobrança do Em Conta ou id da cobrança no GDASH")
            String referencia,

            @Schema(description = "Valor da cobrança (cancelamento e vencimento) ou valor da baixa manual")
            BigDecimal valor,

            @Schema(description = "Motivo informado; na mudança de vencimento, a data anterior e a nova")
            String motivo) {}

    @Schema(name = "PaginaRevisaoFinanceira")
    record PaginaResponse(
            @Schema(requiredMode = REQUIRED) List<RegistroResponse> itens,
            @Schema(requiredMode = REQUIRED) long total) {}

    @GetMapping
    @Operation(
            operationId = "listarRevisaoFinanceira",
            summary = "Cancelamentos, mudanças de vencimento e baixas manuais do GDASH no período, por usuário"
                    + " (auditoria:consultar-financeiro)")
    PaginaResponse listar(
            @RequestParam LocalDate de,
            @RequestParam LocalDate ate,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) List<Tipo> tipo,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "50") @Min(1) @Max(RevisaoFinanceira.TAMANHO_MAXIMO) int tamanho) {
        RevisaoFinanceira.Pagina p =
                revisao.listar(new RevisaoFinanceira.Filtro(de, ate, usuarioId, tipo), pagina, tamanho);
        Map<Long, String> nomes = nomes(p.itens());
        return new PaginaResponse(
                p.itens().stream()
                        .map(r -> new RegistroResponse(
                                r.tipo(),
                                r.ocorridoEm(),
                                new AutorResponse(
                                        r.autorId(), nomes.getOrDefault(r.autorId(), "Usuário #" + r.autorId())),
                                r.associadoId(),
                                r.associadoNome(),
                                r.referencia(),
                                r.valor(),
                                r.motivo()))
                        .toList(),
                p.total());
    }

    @GetMapping(path = "/exportacao", produces = "text/csv")
    @Operation(
            operationId = "exportarRevisaoFinanceira",
            summary = "CSV do relatório de revisão no filtro (auditoria:consultar-financeiro)")
    ResponseEntity<byte[]> exportar(
            @RequestParam LocalDate de,
            @RequestParam LocalDate ate,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) List<Tipo> tipo) {
        List<RevisaoFinanceira.Registro> todos = revisao.todos(new RevisaoFinanceira.Filtro(de, ate, usuarioId, tipo));
        String csv = RevisaoFinanceira.csv(todos, nomes(todos));
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"revisao-financeira-" + de + "-a-" + ate + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    private Map<Long, String> nomes(List<RevisaoFinanceira.Registro> registros) {
        Set<Long> ids = new HashSet<>();
        registros.forEach(r -> ids.add(r.autorId()));
        return autoria.nomes(ids);
    }
}

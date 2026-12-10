package br.com.emconta.faturamento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.faturamento.CobrancasHistoricasGdash.Situacao;
import br.com.emconta.faturamento.cobrancas.CobrancasGdash;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cobranças históricas do GDASH (somente leitura) e a baixa manual das que ficaram em aberto. Consulta com
 * {@code cobrancas:consultar}; baixa manual com {@code cobrancas-gdash:baixar}, só do administrador.
 */
@RestController
@RequestMapping(path = "/api/v1/cobrancas-gdash", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Cobranças do GDASH", description = "Histórico importado do GDASH; não vai à Solução 360")
class CobrancasGdashController {

    private final CobrancasGdash cobrancas;
    private final Autoria autoria;

    CobrancasGdashController(CobrancasGdash cobrancas, Autoria autoria) {
        this.cobrancas = cobrancas;
        this.autoria = autoria;
    }

    @Schema(name = "BaixaManualGdash")
    record BaixaManualResponse(
            @Schema(requiredMode = REQUIRED) LocalDate data,
            @Schema(requiredMode = REQUIRED) BigDecimal valor,
            @Schema(requiredMode = REQUIRED) String observacao,
            AutorResponse autor) {}

    @Schema(name = "AutorCobrancaGdash")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "CobrancaGdash", description = "Cobrança histórica do GDASH (somente leitura)")
    record CobrancaResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, description = "Id da cobrança no GDASH")
            String gdashId,

            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            Long ucId,
            String ucNumero,
            @Schema(description = "AAAA-MM") String competencia,
            LocalDate vencimento,
            LocalDate pagamento,
            @Schema(requiredMode = REQUIRED) Situacao situacao,

            @Schema(description = "Status original no GDASH")
            String situacaoGdash,

            String codigoBarras,
            BigDecimal valorTotal,
            BigDecimal valorPago,
            BigDecimal multasJuros,
            BigDecimal desconto,
            BigDecimal valorFaturaConcessionaria,
            BigDecimal outrosValoresSpe,
            BigDecimal consumoCompensadoKwh,
            String usinaNome,
            Long usinaId,

            @Schema(description = "Endereço da cobrança no GDASH")
            String url,

            BaixaManualResponse baixaManual,
            @Schema(requiredMode = REQUIRED) Instant importadaEm,
            @Schema(requiredMode = REQUIRED) Instant atualizadaEm,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "TotaisCobrancasGdash")
    record TotaisResponse(
            @Schema(requiredMode = REQUIRED) BigDecimal total,
            @Schema(requiredMode = REQUIRED) BigDecimal pago,
            @Schema(requiredMode = REQUIRED) BigDecimal aberto,
            @Schema(requiredMode = REQUIRED) BigDecimal vencido) {}

    @Schema(name = "PaginaCobrancasGdash")
    record PaginaResponse(
            @Schema(requiredMode = REQUIRED) List<CobrancaResponse> itens,
            @Schema(requiredMode = REQUIRED) long total,
            @Schema(requiredMode = REQUIRED) TotaisResponse totais) {}

    @Schema(name = "EventoCobrancaGdash")
    record EventoResponse(
            @Schema(requiredMode = REQUIRED) String tipo,
            String detalhe,
            AutorResponse autor,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "DetalheCobrancaGdash")
    record DetalheResponse(
            @Schema(requiredMode = REQUIRED) CobrancaResponse cobranca,
            @Schema(requiredMode = REQUIRED) List<EventoResponse> eventos) {}

    @Schema(name = "BaixaManualGdashRequest")
    record BaixaManualRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) @NotNull LocalDate data,
            @Schema(requiredMode = REQUIRED) @NotNull BigDecimal valor,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = 300)
            String observacao) {}

    @GetMapping
    @Operation(
            operationId = "listarCobrancasGdash",
            summary = "Cobranças históricas do GDASH com filtros e somas (cobrancas:consultar)")
    PaginaResponse listar(
            @RequestParam(required = false) Long associadoId,
            @RequestParam(required = false) List<Situacao> situacao,
            @RequestParam(required = false) @Size(max = 7) String competencia,
            @RequestParam(required = false) Long instituicaoId,
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) Boolean baixaManual,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(CobrancasGdash.TAMANHO_MAXIMO) int tamanho) {
        CobrancasGdash.Pagina p = cobrancas.listar(
                new CobrancasGdash.Filtro(
                        associadoId, situacao, competencia(competencia), instituicaoId, busca, baixaManual),
                pagina,
                tamanho);
        Map<Long, String> nomes = nomes(p.itens());
        return new PaginaResponse(
                p.itens().stream().map(c -> resposta(c, nomes)).toList(),
                p.total(),
                new TotaisResponse(
                        p.resumo().total(),
                        p.resumo().pago(),
                        p.resumo().aberto(),
                        p.resumo().vencido()));
    }

    @GetMapping(path = "/exportacao", produces = "text/csv")
    @Operation(operationId = "exportarCobrancasGdash", summary = "CSV do filtro (cobrancas:consultar)")
    ResponseEntity<byte[]> exportar(
            @RequestParam(required = false) Long associadoId,
            @RequestParam(required = false) List<Situacao> situacao,
            @RequestParam(required = false) @Size(max = 7) String competencia,
            @RequestParam(required = false) Long instituicaoId,
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) Boolean baixaManual) {
        String csv = cobrancas.csv(new CobrancasGdash.Filtro(
                associadoId, situacao, competencia(competencia), instituicaoId, busca, baixaManual));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cobrancas-gdash.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/{id}")
    @Operation(operationId = "obterCobrancaGdash", summary = "Cobrança do GDASH com a trilha (cobrancas:consultar)")
    @ApiResponse(responseCode = "404", description = "COBRANCA_GDASH_NAO_ENCONTRADA")
    DetalheResponse obter(@PathVariable long id) {
        CobrancasGdash.Detalhe d = cobrancas.detalhe(id);
        Set<Long> ids = new HashSet<>(nomes(List.of(d.cobranca())).keySet());
        d.eventos().forEach(e -> {
            if (e.autorId() != null) {
                ids.add(e.autorId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return new DetalheResponse(
                resposta(d.cobranca(), nomes),
                d.eventos().stream()
                        .map(e -> new EventoResponse(e.tipo(), e.detalhe(), autor(e.autorId(), nomes), e.ocorridoEm()))
                        .toList());
    }

    @PostMapping(path = "/{id}/baixa-manual", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "registrarBaixaManualGdash",
            summary = "Registra o pagamento de uma cobrança do GDASH em aberto, recebido fora do GDASH; prevalece sobre"
                    + " reimportações (cobrancas-gdash:baixar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE ou COBRANCA_JA_PAGA")
    DetalheResponse baixaManual(@PathVariable long id, @Valid @RequestBody BaixaManualRequest corpo) {
        cobrancas.registrarBaixaManual(
                autoria.usuarioAtual(), id, corpo.versao(), corpo.data(), corpo.valor(), corpo.observacao());
        return obter(id);
    }

    private Map<Long, String> nomes(List<CobrancasGdash.Cobranca> itens) {
        Set<Long> ids = new HashSet<>();
        itens.forEach(c -> {
            if (c.baixaManual() != null && c.baixaManual().autorId() != null) {
                ids.add(c.baixaManual().autorId());
            }
        });
        return autoria.nomes(ids);
    }

    private static CobrancaResponse resposta(CobrancasGdash.Cobranca c, Map<Long, String> nomes) {
        return new CobrancaResponse(
                c.id(),
                c.gdashId(),
                c.associadoId(),
                c.associadoNome(),
                c.ucId(),
                c.ucNumero(),
                c.competencia() == null ? null : c.competencia().toString(),
                c.vencimento(),
                c.pagamento(),
                c.situacao(),
                c.situacaoGdash(),
                c.codigoBarras(),
                c.valorTotal(),
                c.valorPago(),
                c.multasJuros(),
                c.desconto(),
                c.valorFaturaConcessionaria(),
                c.outrosValoresSpe(),
                c.consumoCompensadoKwh(),
                c.usinaNome(),
                c.usinaId(),
                c.url(),
                c.baixaManual() == null
                        ? null
                        : new BaixaManualResponse(
                                c.baixaManual().data(),
                                c.baixaManual().valor(),
                                c.baixaManual().observacao(),
                                autor(c.baixaManual().autorId(), nomes)),
                c.importadaEm(),
                c.atualizadaEm(),
                c.versao());
    }

    private static AutorResponse autor(Long id, Map<Long, String> nomes) {
        return id == null ? null : new AutorResponse(id, nomes.getOrDefault(id, "Usuário #" + id));
    }

    private static YearMonth competencia(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return YearMonth.parse(texto);
        } catch (DateTimeParseException e) {
            throw FalhaFaturas.camposInvalidos(Map.of("competencia", "Use o formato AAAA-MM."));
        }
    }
}

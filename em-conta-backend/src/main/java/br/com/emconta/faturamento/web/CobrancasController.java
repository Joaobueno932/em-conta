package br.com.emconta.faturamento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.UnidadesConsumidoras;
import br.com.emconta.configuracoes.ConfiguracoesSimulador;
import br.com.emconta.faturamento.cobrancas.Cobrancas;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Cobranca;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Situacao;
import br.com.emconta.faturamento.cobrancas.ConsultaCobrancas;
import br.com.emconta.faturamento.cobrancas.EmissaoCobrancas;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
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
import org.springframework.http.HttpStatus;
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
 * Cobranças Em Conta (FN, FD, GC, GL e OV-F). Permissões em SecurityConfiguration: {@code cobrancas:consultar},
 * {@code cobrancas:emitir}, {@code cobrancas:cancelar} e {@code cobrancas:disponibilizar}, só do administrador.
 */
@RestController
@RequestMapping(path = "/api/v1/cobrancas", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Cobranças", description = "Cobranças emitidas na Solução 360 (boleto híbrido e Pix)")
class CobrancasController {

    private final ConsultaCobrancas consulta;
    private final EmissaoCobrancas emissao;
    private final UnidadesConsumidoras ucs;
    private final Autoria autoria;
    private final ConfiguracoesSimulador simulador;

    CobrancasController(
            ConsultaCobrancas consulta,
            EmissaoCobrancas emissao,
            UnidadesConsumidoras ucs,
            Autoria autoria,
            ConfiguracoesSimulador simulador) {
        this.consulta = consulta;
        this.emissao = emissao;
        this.ucs = ucs;
        this.autoria = autoria;
        this.simulador = simulador;
    }

    // ------------------------------------------------------------------ DTOs

    @Schema(name = "CobrancaResumo")
    record ResumoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "COB-2609-0001")
            String codigo,

            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            @Schema(requiredMode = REQUIRED) long ucId,
            @Schema(requiredMode = REQUIRED) String ucNumero,

            @Schema(requiredMode = REQUIRED, example = "2026-09")
            String competencia,

            @Schema(requiredMode = REQUIRED) LocalDate vencimento,
            @Schema(requiredMode = REQUIRED) BigDecimal valor,
            BigDecimal recebido,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {
                        "PROCESSANDO",
                        "AGUARDANDO",
                        "VENCIDA",
                        "PARCIAL",
                        "PAGA",
                        "RENEGOCIADA",
                        "FALHA",
                        "CANCELADA"
                    })
            String situacao,

            @Schema(requiredMode = REQUIRED) boolean emissaoIncerta,
            @Schema(requiredMode = REQUIRED) boolean bloqueadaS360,
            @Schema(requiredMode = REQUIRED) boolean faturaSubstituida,
            String observacao,
            @Schema(requiredMode = REQUIRED) Instant criadaEm,
            @Schema(requiredMode = REQUIRED) String criadaPor) {}

    @Schema(name = "ResumoCobrancas", description = "Somas do filtro; canceladas e com falha fora")
    record TotaisResponse(
            @Schema(requiredMode = REQUIRED) BigDecimal emitido,
            @Schema(requiredMode = REQUIRED) BigDecimal recebido,
            @Schema(requiredMode = REQUIRED) BigDecimal aberto,
            @Schema(requiredMode = REQUIRED) BigDecimal vencido) {}

    @Schema(name = "PaginaCobrancas")
    record PaginaResponse(
            @Schema(requiredMode = REQUIRED) List<ResumoResponse> itens,
            @Schema(requiredMode = REQUIRED) long total,
            @Schema(requiredMode = REQUIRED) TotaisResponse resumo) {}

    @Schema(name = "EventoCobranca")
    record EventoResponse(
            @Schema(requiredMode = REQUIRED) String tipo,
            String detalhe,
            @Schema(description = "Ausente: o sistema") String autor,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "PagamentoCobranca", description = "Valores discriminados pela Solução 360")
    record PagamentoResponse(
            BigDecimal valorPago,
            BigDecimal juros,
            BigDecimal multa,
            BigDecimal desconto,
            BigDecimal acrescimo,
            LocalDate dataBaixa,
            LocalDate dataCompensacao) {}

    @Schema(name = "Cobranca", description = "Detalhe; linha digitável e Pix só depois do registro")
    record DetalheResponse(
            @Schema(requiredMode = REQUIRED) ResumoResponse resumo,
            @Schema(requiredMode = REQUIRED) long faturaId,
            String faturaIdentificador,
            @Schema(requiredMode = REQUIRED) String modeloComercial,
            @Schema(requiredMode = REQUIRED) BigDecimal energiaKwh,

            @Schema(requiredMode = REQUIRED, description = "Tarifa usada no cálculo (R$/kWh)")
            BigDecimal tarifaKwh,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "SIMULADOR: tarifa sem tributos da configuração do simulador (desde 15/12/2026);"
                            + " FATURA e INFORMADA: cobranças anteriores",
                    allowableValues = {"FATURA", "INFORMADA", "SIMULADOR"})
            String tarifaOrigem,

            @Schema(description = "Classificação tarifária da UC usada (origem SIMULADOR)")
            String classificacaoTarifaria,

            @Schema(description = "Versão da configuração do simulador usada (origem SIMULADOR)")
            Integer configuracaoSimuladorVersao,

            @Schema(description = "Tarifa lida da fatura, só como referência (origem SIMULADOR)")
            BigDecimal tarifaFaturaKwh,

            @Schema(requiredMode = REQUIRED, description = "Desconto aplicado (%), até duas casas decimais")
            BigDecimal descontoPercentual,

            String linhaDigitavel,
            String codigoBarras,

            @Schema(description = "Pix copia e cola do boleto híbrido; ausente quando não veio")
            String pixCopiaCola,

            String nossoNumero,
            String tituloIdExterno,
            String boletoIdExterno,
            Integer situacaoTituloS360,
            Integer situacaoBoletoS360,
            Integer statusCnabS360,
            @Schema(requiredMode = REQUIRED) PagamentoResponse pagamento,
            String falhaMotivo,
            Instant disponibilizadaEm,
            Instant consultadaEm,
            @Schema(requiredMode = REQUIRED) List<EventoResponse> eventos,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "ConferenciaCobranca", description = "Base de cálculo e aptidão da UC na competência")
    record ConferenciaResponse(
            @Schema(requiredMode = REQUIRED) long ucId,
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            @Schema(requiredMode = REQUIRED) String ucNumero,
            @Schema(requiredMode = REQUIRED) String competencia,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"APTA", "ALERTA", "IMPEDITIVA", "EMITIDA"})
            String aptidao,

            @Schema(requiredMode = REQUIRED) List<String> motivos,
            Long faturaId,
            BigDecimal energiaKwh,

            @Schema(description = "Tarifa sem tributos da configuração do simulador para a classificação da UC")
            BigDecimal tarifaKwh,

            @Schema(allowableValues = {"SIMULADOR"}) String tarifaOrigem,

            @Schema(description = "Classificação tarifária da UC; vazia impede a emissão")
            String classificacaoTarifaria,

            @Schema(description = "Versão vigente da configuração do simulador")
            Integer configuracaoSimuladorVersao,

            @Schema(description = "Tarifa lida da fatura, só como referência")
            BigDecimal tarifaFaturaKwh,

            @Schema(description = "Desconto do associado ou, sem ele, o parâmetro geral (%)")
            BigDecimal descontoPercentual,

            BigDecimal valor,
            LocalDate vencimento,
            String modeloComercial,
            Long cobrancaExistenteId) {

        static ConferenciaResponse de(EmissaoCobrancas.Conferencia c) {
            return new ConferenciaResponse(
                    c.ucId(),
                    c.associadoId(),
                    c.associadoNome(),
                    c.ucNumero(),
                    c.competencia().toString(),
                    c.aptidao().name(),
                    c.motivos(),
                    c.faturaId(),
                    c.energiaKwh(),
                    c.tarifaKwh(),
                    c.tarifaOrigem() == null ? null : c.tarifaOrigem().name(),
                    c.classificacaoTarifaria() == null
                            ? null
                            : c.classificacaoTarifaria().name(),
                    c.configuracaoSimuladorVersao(),
                    c.tarifaFaturaKwh(),
                    c.descontoPercentual(),
                    c.valor(),
                    c.vencimento(),
                    c.modeloComercial(),
                    c.cobrancaExistenteId());
        }
    }

    @Schema(name = "NovaCobrancaRequest")
    record NovaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long ucId,

            @Schema(requiredMode = REQUIRED, example = "2026-09") @NotNull @Size(max = 7)
            String competencia,

            @Schema(description = "Ausente: o sugerido pelo dia de vencimento configurado")
            LocalDate vencimento) {}

    @Schema(name = "ConferenciaLoteRequest")
    record ConferenciaLoteRequest(
            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = 7)
            String competencia,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = EmissaoCobrancas.MAXIMO_LOTE)
            List<Long> ucIds) {}

    @Schema(name = "ItemLoteRequest")
    record ItemLoteRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long ucId) {}

    @Schema(name = "LoteCobrancasRequest")
    record LoteRequest(
            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = 7)
            String competencia,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = EmissaoCobrancas.MAXIMO_LOTE)
            List<@Valid ItemLoteRequest> itens,

            LocalDate vencimento) {}

    @Schema(name = "ResultadoLoteCobranca")
    record ResultadoLoteResponse(
            @Schema(requiredMode = REQUIRED) long ucId, Long cobrancaId, String codigo, String situacao, String erro) {}

    @Schema(name = "UcComFatura")
    record UcComFaturaResponse(
            @Schema(requiredMode = REQUIRED) long ucId,
            @Schema(requiredMode = REQUIRED) String ucNumero,
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            @Schema(requiredMode = REQUIRED) long faturaId,

            @Schema(description = "B1 a B4 ou MT; vazia impede a emissão")
            String classificacaoTarifaria) {}

    @Schema(name = "CancelamentoCobrancaRequest")
    record CancelamentoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED) @Size(max = 300)
            String motivo) {}

    @Schema(name = "VencimentoCobrancaRequest")
    record VencimentoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) @NotNull LocalDate vencimento) {}

    @Schema(name = "DisponibilizacaoCobrancaRequest")
    record DisponibilizacaoRequest(
            @Schema(requiredMode = REQUIRED, description = "EMAIL e/ou WHATSAPP") @NotNull @Size(max = 2)
            List<String> canais) {}

    // ------------------------------------------------------------------ consulta

    @GetMapping
    @Operation(operationId = "listarCobrancas", summary = "Lista com filtros e somas (cobrancas:consultar)")
    PaginaResponse listar(
            @RequestParam(required = false) LocalDate inicio,
            @RequestParam(required = false) LocalDate fim,
            @RequestParam(required = false) List<Situacao> situacao,
            @RequestParam(required = false) Long associadoId,
            @RequestParam(required = false) Long ucId,
            @RequestParam(required = false) @Size(max = 7) String competencia,
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(ConsultaCobrancas.TAMANHO_MAXIMO) int tamanho,
            @RequestParam(required = false) Long instituicaoId) {
        ConsultaCobrancas.Pagina p = consulta.listar(
                new ConsultaCobrancas.Filtro(
                        inicio,
                        fim,
                        situacao,
                        associadoId,
                        ucId,
                        competencia(competencia, false),
                        busca,
                        instituicaoId),
                pagina,
                tamanho);
        return new PaginaResponse(
                resumos(p.itens()),
                p.total(),
                new TotaisResponse(
                        p.resumo().emitido(),
                        p.resumo().recebido(),
                        p.resumo().aberto(),
                        p.resumo().vencido()));
    }

    @GetMapping(path = "/exportacao", produces = "text/csv")
    @Operation(operationId = "exportarCobrancas", summary = "CSV das cobranças do filtro (cobrancas:consultar)")
    ResponseEntity<byte[]> exportar(
            @RequestParam(required = false) LocalDate inicio,
            @RequestParam(required = false) LocalDate fim,
            @RequestParam(required = false) List<Situacao> situacao,
            @RequestParam(required = false) @Size(max = 7) String competencia,
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) Long instituicaoId) {
        String csv = consulta.csv(new ConsultaCobrancas.Filtro(
                inicio, fim, situacao, null, null, competencia(competencia, false), busca, instituicaoId));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cobrancas.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping(path = "/diferencas-tarifa/exportacao", produces = "text/csv")
    @Operation(
            operationId = "exportarDiferencasTarifa",
            summary =
                    "CSV das cobranças emitidas com a tarifa da fatura ou informada, recalculadas com a tarifa sem"
                            + " tributos da configuração do simulador vigente na competência; só relatório, nada muda (cobrancas:consultar)")
    ResponseEntity<byte[]> exportarDiferencasTarifa() {
        String csv = consulta.csvDiferencaTarifa(simulador::vigenteNaCompetencia);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"diferencas-tarifa.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/{id}")
    @Operation(
            operationId = "obterCobranca",
            summary = "Detalhe com composição, pagamento e histórico (cobrancas:consultar)")
    DetalheResponse obter(@PathVariable long id) {
        return detalhe(id);
    }

    @GetMapping(path = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(operationId = "pdfCobranca", summary = "PDF do boleto, depois do registro (cobrancas:consultar)")
    ResponseEntity<byte[]> pdf(@PathVariable long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"boleto-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(consulta.pdf(id));
    }

    @GetMapping("/contexto")
    @Operation(
            operationId = "contextoCobranca",
            summary = "Base de cálculo e aptidão para gerar a cobrança de uma UC (cobrancas:emitir)")
    ConferenciaResponse contexto(
            @RequestParam long ucId,
            @RequestParam @Size(max = 7) String competencia,
            @RequestParam(required = false) LocalDate vencimento) {
        return ConferenciaResponse.de(emissao.conferir(ucId, competencia(competencia, true), vencimento));
    }

    @GetMapping("/lotes/ucs")
    @Operation(operationId = "ucsDoLote", summary = "UCs com fatura vigente na competência (cobrancas:emitir)")
    List<UcComFaturaResponse> ucsDoLote(
            @RequestParam @Size(max = 7) String competencia,
            @RequestParam(defaultValue = "false") boolean semClassificacao) {
        return consulta.ucsComFatura(competencia(competencia, true), semClassificacao).stream()
                .map(u -> new UcComFaturaResponse(
                        u.ucId(),
                        u.ucNumero(),
                        u.associadoId(),
                        u.associadoNome(),
                        u.faturaId(),
                        u.classificacaoTarifaria()))
                .toList();
    }

    // ------------------------------------------------------------------ emissão

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "emitirCobranca",
            summary = "Gera a cobrança e envia à Solução 360; o registro do boleto é assíncrono (cobrancas:emitir)")
    ResponseEntity<DetalheResponse> emitir(@Valid @RequestBody NovaRequest corpo) {
        long id = emissao.emitir(
                autoria.usuarioAtual(), corpo.ucId(), competencia(corpo.competencia(), true), corpo.vencimento());
        return ResponseEntity.status(HttpStatus.CREATED).body(detalhe(id));
    }

    @PostMapping(path = "/lotes/conferencia", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "conferirLoteCobrancas", summary = "Aptidão de cada UC do lote (cobrancas:emitir)")
    List<ConferenciaResponse> conferirLote(@Valid @RequestBody ConferenciaLoteRequest corpo) {
        YearMonth c = competencia(corpo.competencia(), true);
        return corpo.ucIds().stream()
                .distinct()
                .map(uc -> ConferenciaResponse.de(emissao.conferir(uc, c, null)))
                .toList();
    }

    @PostMapping(path = "/lotes", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "gerarLoteCobrancas",
            summary =
                    "Gera e envia as cobranças das UCs; resultado por UC, sem interromper nas falhas (cobrancas:emitir)")
    List<ResultadoLoteResponse> gerarLote(@Valid @RequestBody LoteRequest corpo) {
        return emissao
                .gerarLote(
                        autoria.usuarioAtual(),
                        competencia(corpo.competencia(), true),
                        corpo.itens().stream().map(ItemLoteRequest::ucId).toList(),
                        corpo.vencimento())
                .stream()
                .map(r -> new ResultadoLoteResponse(
                        r.ucId(),
                        r.cobrancaId(),
                        r.codigo(),
                        r.situacao() == null ? null : r.situacao().name(),
                        r.erro()))
                .toList();
    }

    @PostMapping("/{id}/nova-tentativa")
    @Operation(
            operationId = "novaTentativaCobranca",
            summary = "Nova tentativa da emissão com falha ou incerta, na mesma cobrança (cobrancas:emitir)")
    DetalheResponse novaTentativa(@PathVariable long id) {
        emissao.novaTentativa(autoria.usuarioAtual(), id);
        return detalhe(id);
    }

    @PostMapping(path = "/{id}/cancelamento", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "cancelarCobranca",
            summary = "Cancela na Solução 360; recusado se o boleto já tem pagamento (cobrancas:cancelar)")
    DetalheResponse cancelar(@PathVariable long id, @Valid @RequestBody CancelamentoRequest corpo) {
        emissao.cancelar(autoria.usuarioAtual(), id, corpo.versao(), corpo.motivo());
        return detalhe(id);
    }

    @PostMapping(path = "/{id}/vencimento", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "alterarVencimentoCobranca",
            summary = "Novo vencimento; recusado se o boleto já tem pagamento (cobrancas:cancelar)")
    DetalheResponse alterarVencimento(@PathVariable long id, @Valid @RequestBody VencimentoRequest corpo) {
        emissao.alterarVencimento(autoria.usuarioAtual(), id, corpo.versao(), corpo.vencimento());
        return detalhe(id);
    }

    @PostMapping(path = "/{id}/disponibilizacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "disponibilizarCobranca",
            summary = "Registra a disponibilização ao associado, só depois do registro (cobrancas:disponibilizar)")
    DetalheResponse disponibilizar(@PathVariable long id, @Valid @RequestBody DisponibilizacaoRequest corpo) {
        emissao.disponibilizar(autoria.usuarioAtual(), id, corpo.canais());
        return detalhe(id);
    }

    // ------------------------------------------------------------------ apoio

    private DetalheResponse detalhe(long id) {
        Cobrancas.Detalhe d = consulta.detalhe(id);
        Cobranca c = d.cobranca();
        Set<Long> autores = new HashSet<>();
        d.eventos().forEach(e -> {
            if (e.autorId() != null) {
                autores.add(e.autorId());
            }
        });
        autores.add(c.criadaPor());
        Map<Long, String> nomes = autoria.nomes(autores);
        var p = c.pagamento();
        var base = consulta.baseTarifa(id);
        return new DetalheResponse(
                resumos(List.of(c)).getFirst(),
                c.faturaId(),
                d.faturaIdentificador(),
                c.modeloComercial(),
                c.energiaKwh(),
                c.tarifaKwh(),
                c.tarifaOrigem().name(),
                base.classificacao(),
                base.versaoConfiguracao(),
                base.tarifaFaturaKwh(),
                c.descontoPercentual(),
                c.linhaDigitavel(),
                c.codigoBarras(),
                c.pixCopiaCola(),
                c.nossoNumero(),
                c.tituloIdExterno(),
                c.boletoIdExterno(),
                c.situacaoTituloS360(),
                c.situacaoBoletoS360(),
                c.statusCnabS360(),
                new PagamentoResponse(
                        p.valorPago(),
                        p.juros(),
                        p.multa(),
                        p.desconto(),
                        p.acrescimo(),
                        p.dataBaixa(),
                        p.dataCompensacao()),
                c.falhaMotivo(),
                c.disponibilizadaEm(),
                c.consultadaEm(),
                d.eventos().stream()
                        .map(e -> new EventoResponse(
                                e.tipo().name(),
                                e.detalhe(),
                                e.autorId() == null ? null : nomes.getOrDefault(e.autorId(), "Usuário #" + e.autorId()),
                                e.ocorridoEm()))
                        .toList(),
                c.versao());
    }

    private List<ResumoResponse> resumos(List<Cobranca> itens) {
        Set<Long> ucIds = new HashSet<>();
        Set<Long> autores = new HashSet<>();
        itens.forEach(c -> {
            ucIds.add(c.ucId());
            autores.add(c.criadaPor());
        });
        Map<Long, UnidadesConsumidoras.ResumoUc> porUc = new java.util.HashMap<>();
        ucs.porIds(ucIds).forEach(u -> porUc.put(u.id(), u));
        Map<Long, String> nomes = autoria.nomes(autores);
        return itens.stream()
                .map(c -> {
                    UnidadesConsumidoras.ResumoUc uc = porUc.get(c.ucId());
                    return new ResumoResponse(
                            c.id(),
                            c.codigo(),
                            c.associadoId(),
                            uc == null ? "—" : uc.associadoNome(),
                            c.ucId(),
                            uc == null ? "—" : uc.numero(),
                            c.competencia().toString(),
                            c.vencimento(),
                            c.valor(),
                            c.pagamento().valorPago(),
                            c.situacao().name(),
                            c.emissaoIncerta(),
                            c.bloqueadaS360(),
                            c.faturaSubstituida(),
                            c.observacao(),
                            c.criadaEm(),
                            nomes.getOrDefault(c.criadaPor(), "Usuário #" + c.criadaPor()));
                })
                .toList();
    }

    private static YearMonth competencia(String valor, boolean obrigatoria) {
        if (valor == null || valor.isBlank()) {
            if (obrigatoria) {
                throw FalhaFaturas.camposInvalidos(Map.of("competencia", "Informe a competência (AAAA-MM)."));
            }
            return null;
        }
        try {
            return YearMonth.parse(valor.strip());
        } catch (DateTimeParseException e) {
            throw FalhaFaturas.camposInvalidos(Map.of("competencia", "Competência inválida. Use AAAA-MM."));
        }
    }
}

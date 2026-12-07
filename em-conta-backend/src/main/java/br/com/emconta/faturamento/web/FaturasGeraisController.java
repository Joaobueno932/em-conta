package br.com.emconta.faturamento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.faturamento.faturas.FaturasRegistradas;
import br.com.emconta.faturamento.faturas.FaturasRegistradas.ConferenciaLista;
import br.com.emconta.faturamento.faturas.FaturasRegistradas.Detalhe;
import br.com.emconta.faturamento.faturas.FaturasRegistradas.Linha;
import br.com.emconta.faturamento.faturas.FaturasRegistradas.Processamento;
import br.com.emconta.faturamento.faturas.ImportacoesFatura;
import br.com.emconta.faturamento.faturas.LotesFatura;
import br.com.emconta.faturamento.faturas.LotesFatura.Lote;
import br.com.emconta.faturamento.web.FaturasApi.AutorResponse;
import br.com.emconta.faturamento.web.FaturasApi.FaturaResponse;
import br.com.emconta.faturamento.web.FaturasApi.ManualRequest;
import br.com.emconta.faturamento.web.FaturasApi.UcResponse;
import br.com.emconta.faturamento.web.FaturasApi.VersaoRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Financeiro — Faturas (decisões provisórias de 06/12/2026): lista geral com processamento e conferência
 * separados, detalhe com as versões (segunda via), inserção manual, conferência e importação em lote com estado
 * por arquivo. A conferência, o descarte, a segunda via e o reprocessamento de uma importação seguem pelas rotas
 * da UC ({@code /associados/{id}/ucs/{ucId}/faturas/importacoes/...}), com o associado e a UC que a linha traz.
 */
@RestController
@RequestMapping(path = "/api/v1/faturas", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Faturas da concessionária", description = "Importação, conferência e registro por UC e competência")
class FaturasGeraisController {

    @Schema(name = "LinhaFatura", description = "Fatura vigente, importação em aberto ou arquivo de lote sem UC")
    record LinhaResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"FATURA", "IMPORTACAO", "ARQUIVO_LOTE"})
            String tipo,

            @Schema(requiredMode = REQUIRED, description = "Id da fatura, da importação ou do arquivo, conforme o tipo")
            long id,

            @Schema(description = "FAT-AAMM-NNNN, só nas faturas")
            String identificador,

            Long associadoId,
            String associadoNome,
            Long ucId,
            String ucNumero,
            @Schema(example = "2026-09") String competencia,
            BigDecimal valorConta,

            @Schema(description = "Ausente = não identificada (não é zero)")
            BigDecimal energiaCompensadaKwh,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ARQUIVO", "MANUAL", "FALHA"})
            String processamento,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"CONFERIDA", "PENDENTE", "DIVERGENCIA", "UC_NAO_LOCALIZADA"})
            String conferencia,

            String nomeArquivo,
            Integer versaoDocumento,
            Long importacaoId,
            Long loteId,

            @Schema(description = "Número lido no campo da UC (arquivo de lote)")
            String ucDocumento,

            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "PaginaFaturas")
    record PaginaResponse(
            @Schema(requiredMode = REQUIRED) List<LinhaResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas,

            @Schema(requiredMode = REQUIRED, description = "Linhas sem filtro")
            long total) {}

    @Schema(name = "EventoFaturaRegistrada")
    record EventoResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {
                        "REGISTRADA",
                        "INSERIDA_MANUALMENTE",
                        "SEGUNDA_VIA_REGISTRADA",
                        "SUBSTITUIDA",
                        "CONFERIDA"
                    })
            String tipo,

            @Schema(requiredMode = REQUIRED) Instant ocorridoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse autor) {}

    @Schema(name = "DetalheFatura")
    record DetalheResponse(
            @Schema(requiredMode = REQUIRED) FaturaResponse fatura,
            @Schema(requiredMode = REQUIRED) UcResponse uc,

            @Schema(requiredMode = REQUIRED, description = "Todas as vias da UC e competência, da mais nova")
            List<FaturaResponse> versoes,

            @Schema(requiredMode = REQUIRED) List<EventoResponse> eventos) {}

    @Schema(name = "ArquivoLoteFatura")
    record ArquivoLoteResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) int ordem,
            @Schema(requiredMode = REQUIRED) String nomeArquivo,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"IMPORTADO", "REPETIDO", "JA_REGISTRADO", "UC_NAO_LOCALIZADA", "FALHA"})
            String situacao,

            String mensagem,
            String ucDocumento,
            Long importacaoId,
            Long ucId,
            Long associadoId,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "LoteFaturas")
    record LoteResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor,
            @Schema(requiredMode = REQUIRED) List<ArquivoLoteResponse> arquivos) {}

    @Schema(name = "LigarUcArquivoRequest")
    record LigarUcRequest(
            @Schema(requiredMode = REQUIRED) @jakarta.validation.constraints.NotNull
            Long versao,

            @Schema(description = "Ausente: tenta localizar de novo pelo número lido")
            Long ucId) {}

    private final FaturasRegistradas faturas;
    private final LotesFatura lotes;
    private final Autoria autoria;
    private final br.com.emconta.associados.UnidadesConsumidoras unidades;

    FaturasGeraisController(
            FaturasRegistradas faturas,
            LotesFatura lotes,
            Autoria autoria,
            br.com.emconta.associados.UnidadesConsumidoras unidades) {
        this.faturas = faturas;
        this.lotes = lotes;
        this.autoria = autoria;
        this.unidades = unidades;
    }

    @GetMapping
    @Operation(
            operationId = "listarFaturas",
            summary =
                    "Faturas vigentes, importações em aberto e arquivos de lote sem UC, da mais recente; busca por UC,"
                            + " titular, arquivo ou número lido (faturas-concessionaria:consultar)")
    PaginaResponse listar(
            @RequestParam(required = false) @Size(max = 100) String busca,
            @Schema(example = "2026-09") @RequestParam(required = false) String competencia,
            @RequestParam(required = false) List<Processamento> processamento,
            @RequestParam(required = false) List<ConferenciaLista> conferencia,
            @RequestParam(required = false) Long associadoId,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanho) {
        YearMonth mes = null;
        if (competencia != null && !competencia.isBlank()) {
            try {
                mes = YearMonth.parse(competencia.strip());
            } catch (DateTimeParseException e) {
                throw br.com.emconta.faturamento.faturas.FalhaFaturas.camposInvalidos(
                        Map.of("competencia", "Competência inválida. Use AAAA-MM."));
            }
        }
        FaturasRegistradas.Pagina resultado = faturas.listar(
                new FaturasRegistradas.Filtro(busca, mes, processamento, conferencia, associadoId), pagina, tamanho);
        var page = resultado.linhas();
        return new PaginaResponse(
                page.getContent().stream().map(l -> linha(l, resultado.ucs())).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                resultado.total());
    }

    @GetMapping("/ucs")
    @Operation(
            operationId = "buscarUcsParaFatura",
            summary = "UCs cadastradas por número, titular ou CPF/CNPJ (início), para a inserção manual e para ligar"
                    + " arquivo sem UC; até 10 (faturas-concessionaria:consultar)")
    List<UcResponse> ucs(@RequestParam @Size(min = 2, max = 100) String busca) {
        return unidades.buscar(busca, 10).stream()
                .map(u -> new UcResponse(
                        u.id(),
                        u.associadoId(),
                        u.associadoNome(),
                        u.numero(),
                        u.concessionariaNome(),
                        u.denominacao()))
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(
            operationId = "obterFatura",
            summary = "Fatura com as versões e a trilha (faturas-concessionaria:consultar)")
    @ApiResponse(responseCode = "404", description = "FATURA_NAO_ENCONTRADA")
    DetalheResponse obter(@PathVariable long id) {
        return detalhe(faturas.detalhe(id));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "inserirFaturaManual",
            summary = "Insere manualmente a fatura de uma UC cadastrada, sem arquivo; sem energia compensada a"
                    + " conferência fica pendente (faturas-concessionaria:importar)")
    @ApiResponse(responseCode = "201", description = "Registrada")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS")
    @ApiResponse(responseCode = "404", description = "UC_NAO_ENCONTRADA")
    @ApiResponse(responseCode = "409", description = "FATURA_JA_REGISTRADA (já há fatura vigente da UC e competência)")
    ResponseEntity<DetalheResponse> inserir(@Valid @RequestBody ManualRequest requisicao) {
        long id = faturas.inserirManual(autoria.usuarioAtual(), requisicao.ucId(), requisicao.dados());
        return ResponseEntity.status(HttpStatus.CREATED).body(detalhe(faturas.detalhe(id)));
    }

    @PostMapping(path = "/{id}/conferencia", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "conferirFatura",
            summary = "Confirma a conferência da fatura pendente (faturas-concessionaria:conferir)")
    @ApiResponse(responseCode = "409", description = "FATURA_JA_CONFERIDA, FATURA_SUBSTITUIDA ou CONFLITO_CONCORRENTE")
    DetalheResponse conferir(@PathVariable long id, @Valid @RequestBody VersaoRequest requisicao) {
        faturas.conferir(autoria.usuarioAtual(), id, requisicao.versao());
        return detalhe(faturas.detalhe(id));
    }

    @PostMapping(path = "/lotes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            operationId = "importarLoteFaturas",
            summary = "Importa até 20 PDFs; cada arquivo tem o seu estado e a UC é localizada pelo campo Número da UC"
                    + " (faturas-concessionaria:importar)")
    @ApiResponse(responseCode = "201", description = "Lote processado, com o estado de cada arquivo")
    @ApiResponse(responseCode = "400", description = "ARQUIVO_INVALIDO (nenhum arquivo ou acima do limite)")
    ResponseEntity<LoteResponse> importarLote(@RequestPart("arquivos") List<MultipartFile> arquivos)
            throws IOException {
        List<ImportacoesFatura.ArquivoEnviado> enviados = new ArrayList<>();
        for (MultipartFile a : arquivos) {
            enviados.add(new ImportacoesFatura.ArquivoEnviado(
                    a.getOriginalFilename(), a.getContentType(), a.getInputStream()));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(lote(lotes.importar(autoria.usuarioAtual(), enviados)));
    }

    @GetMapping("/lotes/{id}")
    @Operation(
            operationId = "obterLoteFaturas",
            summary = "Lote com o estado de cada arquivo (faturas-concessionaria:consultar)")
    LoteResponse obterLote(@PathVariable long id) {
        return lote(lotes.lote(id));
    }

    @PostMapping(path = "/lotes/{id}/arquivos/{arquivoId}/uc", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "ligarUcArquivoLote",
            summary = "Liga o arquivo sem UC localizada a uma UC (ou tenta localizar de novo) e abre a importação"
                    + " (faturas-concessionaria:importar)")
    @ApiResponse(
            responseCode = "409",
            description = "ARQUIVO_JA_TRATADO, UC_NAO_LOCALIZADA (sem ucId e o número continua sem UC única) ou"
                    + " CONFLITO_CONCORRENTE")
    LoteResponse ligarUc(
            @PathVariable long id, @PathVariable long arquivoId, @Valid @RequestBody LigarUcRequest requisicao) {
        lotes.ligarUc(autoria.usuarioAtual(), id, arquivoId, requisicao.versao(), requisicao.ucId());
        return lote(lotes.lote(id));
    }

    private LoteResponse lote(Lote lote) {
        Map<Long, String> nomes = autoria.nomes(List.of(lote.criadoPor()));
        return new LoteResponse(
                lote.id(),
                lote.criadoEm(),
                autor(lote.criadoPor(), nomes),
                lote.arquivos().stream()
                        .map(a -> new ArquivoLoteResponse(
                                a.id(),
                                a.ordem(),
                                a.nomeArquivo(),
                                a.situacao().name(),
                                a.mensagem(),
                                a.ucDocumento(),
                                a.importacaoId(),
                                a.ucId(),
                                a.associadoId(),
                                a.versao()))
                        .toList());
    }

    private DetalheResponse detalhe(Detalhe d) {
        Set<Long> autores = new HashSet<>();
        d.versoes().forEach(f -> {
            autores.add(f.registradaPor());
            if (f.conferidaPor() != null) {
                autores.add(f.conferidaPor());
            }
        });
        d.eventos().forEach(e -> autores.add(e.autorId()));
        Map<Long, String> nomes = autoria.nomes(autores);
        ResumoUc uc = d.uc();
        return new DetalheResponse(
                FaturasController.fatura(d.fatura(), nomes),
                new UcResponse(
                        uc.id(),
                        uc.associadoId(),
                        uc.associadoNome(),
                        uc.numero(),
                        uc.concessionariaNome(),
                        uc.denominacao()),
                d.versoes().stream()
                        .map(f -> FaturasController.fatura(f, nomes))
                        .toList(),
                d.eventos().stream()
                        .map(e -> new EventoResponse(e.tipo().name(), e.ocorridoEm(), autor(e.autorId(), nomes)))
                        .toList());
    }

    private static LinhaResponse linha(Linha l, Map<Long, ResumoUc> ucs) {
        ResumoUc uc = l.ucId() == null ? null : ucs.get(l.ucId());
        String identificador = l.tipo() == FaturasRegistradas.TipoLinha.FATURA && l.competencia() != null
                ? br.com.emconta.faturamento.faturas.Faturas.identificador(l.id(), YearMonth.parse(l.competencia()))
                : null;
        return new LinhaResponse(
                l.tipo().name(),
                l.id(),
                identificador,
                l.associadoId(),
                uc == null ? null : uc.associadoNome(),
                l.ucId(),
                uc == null ? null : uc.numero(),
                l.competencia(),
                l.valorConta(),
                l.energiaCompensadaKwh(),
                l.processamento().name(),
                l.conferencia().name(),
                l.nomeArquivo(),
                l.versaoDocumento(),
                l.importacaoId(),
                l.loteId(),
                l.ucDocumento(),
                l.ocorridoEm());
    }

    private static AutorResponse autor(long id, Map<Long, String> nomes) {
        return new AutorResponse(id, nomes.getOrDefault(id, "—"));
    }
}

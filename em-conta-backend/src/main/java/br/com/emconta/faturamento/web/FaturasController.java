package br.com.emconta.faturamento.web;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.faturamento.faturas.ConsultaFaturas;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import br.com.emconta.faturamento.faturas.Faturas.Fatura;
import br.com.emconta.faturamento.faturas.Faturas.Importacao;
import br.com.emconta.faturamento.faturas.Faturas.ImportacaoResumo;
import br.com.emconta.faturamento.faturas.ImportacoesFatura;
import br.com.emconta.faturamento.faturas.ImportacoesFatura.EmConflito;
import br.com.emconta.faturamento.faturas.ImportacoesFatura.Importada;
import br.com.emconta.faturamento.web.FaturasApi.AutorResponse;
import br.com.emconta.faturamento.web.FaturasApi.ConfirmacaoRequest;
import br.com.emconta.faturamento.web.FaturasApi.DadosResponse;
import br.com.emconta.faturamento.web.FaturasApi.DescarteRequest;
import br.com.emconta.faturamento.web.FaturasApi.DivergenciaResponse;
import br.com.emconta.faturamento.web.FaturasApi.EventoResponse;
import br.com.emconta.faturamento.web.FaturasApi.FaturaResponse;
import br.com.emconta.faturamento.web.FaturasApi.FaturasDaUcResponse;
import br.com.emconta.faturamento.web.FaturasApi.IdentificacaoUcRequest;
import br.com.emconta.faturamento.web.FaturasApi.IdentificacaoUcResponse;
import br.com.emconta.faturamento.web.FaturasApi.ImportacaoEnviadaResponse;
import br.com.emconta.faturamento.web.FaturasApi.ImportacaoResponse;
import br.com.emconta.faturamento.web.FaturasApi.ImportacaoResumoResponse;
import br.com.emconta.faturamento.web.FaturasApi.UcResponse;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.ContentDisposition;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Faturas da concessionária no fluxo da UC: importação do PDF, conferência e registro, ou descarte. As
 * permissões de cada rota são exigidas na SecurityConfiguration do módulo de acesso; a relação associado
 * ↔ UC ↔ importação, nos serviços. Importar não gera cobrança, não confirma pagamento nem ativa o
 * associado.
 */
@RestController
@RequestMapping(
        path = "/api/v1/associados/{associadoId}/ucs/{ucId}/faturas",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Faturas da concessionária", description = "Importação, conferência e registro por UC e competência")
class FaturasController {

    private final ImportacoesFatura importacoes;
    private final ConsultaFaturas consulta;
    private final Autoria autoria;

    FaturasController(ImportacoesFatura importacoes, ConsultaFaturas consulta, Autoria autoria) {
        this.importacoes = importacoes;
        this.consulta = consulta;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(
            operationId = "faturasDaUc",
            summary = "Faturas registradas e importações da UC (faturas-concessionaria:consultar)")
    @ApiResponse(responseCode = "404", description = "UC_NAO_ENCONTRADA (inexistente ou de outro associado)")
    FaturasDaUcResponse listar(@PathVariable long associadoId, @PathVariable long ucId) {
        ResumoUc uc = consulta.uc(associadoId, ucId);
        List<Fatura> faturas = consulta.faturas(ucId);
        List<ImportacaoResumo> lista = consulta.importacoes(ucId);
        Set<Long> autores = new HashSet<>();
        faturas.forEach(f -> {
            autores.add(f.registradaPor());
            if (f.conferidaPor() != null) {
                autores.add(f.conferidaPor());
            }
        });
        lista.forEach(i -> autores.add(i.criadoPor()));
        Map<Long, String> nomes = autoria.nomes(autores);
        return new FaturasDaUcResponse(
                new UcResponse(
                        uc.id(),
                        uc.associadoId(),
                        uc.associadoNome(),
                        uc.numero(),
                        uc.concessionariaNome(),
                        uc.denominacao()),
                faturas.stream().map(f -> fatura(f, nomes)).toList(),
                lista.stream().map(i -> resumo(i, nomes)).toList());
    }

    @PostMapping(path = "/importacoes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            operationId = "importarFaturaDaUc",
            summary = "Lê o PDF da fatura, guarda o original e abre a conferência (faturas-concessionaria:importar)")
    @ApiResponse(responseCode = "201", description = "Importação AGUARDANDO_CONFERENCIA")
    @ApiResponse(responseCode = "200", description = "O mesmo arquivo já estava em aberto nesta UC (repetida)")
    @ApiResponse(
            responseCode = "400",
            description = "ARQUIVO_INVALIDO (tipo, extensão, estrutura, senha, páginas, sem texto)")
    @ApiResponse(responseCode = "404", description = "UC_NAO_ENCONTRADA")
    @ApiResponse(responseCode = "409", description = "FATURA_JA_IMPORTADA (o arquivo já originou uma fatura)")
    @ApiResponse(responseCode = "413", description = "ARQUIVO_MUITO_GRANDE")
    @ApiResponse(responseCode = "503", description = "ARMAZENAMENTO_NAO_CONFIGURADO ou ARMAZENAMENTO_INDISPONIVEL")
    ResponseEntity<ImportacaoEnviadaResponse> importar(
            @PathVariable long associadoId, @PathVariable long ucId, @RequestPart("arquivo") MultipartFile arquivo)
            throws IOException {
        Importada importada = importacoes.importar(
                autoria.usuarioAtual(),
                associadoId,
                ucId,
                new ImportacoesFatura.ArquivoEnviado(
                        arquivo.getOriginalFilename(), arquivo.getContentType(), arquivo.getInputStream()));
        ImportacaoResponse corpo = detalhe(ucId, importada.importacaoId());
        return ResponseEntity.status(importada.repetida() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(new ImportacaoEnviadaResponse(importada.repetida(), corpo));
    }

    @GetMapping("/importacoes/{importacaoId}")
    @Operation(
            operationId = "importacaoFaturaDaUc",
            summary =
                    "Importação com verificações, dados e histórico, para a conferência (faturas-concessionaria:consultar)")
    @ApiResponse(responseCode = "404", description = "UC_NAO_ENCONTRADA ou IMPORTACAO_NAO_ENCONTRADA")
    ImportacaoResponse importacao(
            @PathVariable long associadoId, @PathVariable long ucId, @PathVariable long importacaoId) {
        consulta.uc(associadoId, ucId);
        return detalhe(ucId, importacaoId);
    }

    @PostMapping(path = "/importacoes/{importacaoId}/confirmacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "confirmarImportacaoFatura",
            summary = "Confere os dados e registra a fatura da UC e competência (faturas-concessionaria:importar)")
    @ApiResponse(responseCode = "201", description = "Fatura registrada; a importação fica CONFIRMADA")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (campos essenciais ausentes ou inválidos)")
    @ApiResponse(
            responseCode = "409",
            description = "CONFLITO_COMPETENCIA (já existe fatura da UC e competência; importação EM_CONFLITO,"
                    + " a existente não muda), UC_DIVERGENTE, UC_NAO_IDENTIFICADA, CONFLITO_CONCORRENTE, IMPORTACAO_JA_CONFIRMADA,"
                    + " IMPORTACAO_DESCARTADA ou FATURA_JA_IMPORTADA")
    ResponseEntity<ImportacaoResponse> confirmar(
            @PathVariable long associadoId,
            @PathVariable long ucId,
            @PathVariable long importacaoId,
            @Valid @RequestBody ConfirmacaoRequest requisicao) {
        var resultado = importacoes.confirmar(
                autoria.usuarioAtual(), associadoId, ucId, importacaoId, requisicao.versao(), requisicao.dados());
        if (resultado instanceof EmConflito conflito) {
            Map<String, Object> extras = new LinkedHashMap<>();
            extras.put("importacaoId", importacaoId);
            extras.put("versao", conflito.versao());
            extras.put("faturaExistenteId", conflito.faturaExistenteId());
            extras.put("faturaExistente", conflito.identificadorExistente());
            extras.put(
                    "divergencias",
                    conflito.divergencias().stream()
                            .map(d -> new DivergenciaResponse(d.campo(), d.existente(), d.importado()))
                            .toList());
            throw FalhaFaturas.conflito(
                    "CONFLITO_COMPETENCIA",
                    conflito.divergencias().isEmpty()
                            ? "Já existe a fatura " + conflito.identificadorExistente() + " desta UC na competência,"
                                    + " com os mesmos dados. Nada foi registrado; a importação ficou em conflito para revisão."
                            : "Já existe a fatura " + conflito.identificadorExistente() + " desta UC na competência,"
                                    + " com dados diferentes. A fatura existente foi preservada e a importação ficou em"
                                    + " conflito para revisão.",
                    extras);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(detalhe(ucId, importacaoId));
    }

    @PostMapping(path = "/importacoes/{importacaoId}/identificacao-uc", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "identificarUcDaImportacao",
            summary = "Informa a UC impressa quando o campo da fatura não foi lido; o servidor compara com a UC"
                    + " selecionada e registra autor e data (faturas-concessionaria:importar)")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (ucImpressa ausente ou com caracteres inválidos)")
    @ApiResponse(
            responseCode = "409",
            description = "UC_DIVERGENTE (a informada é outra UC, ou a leitura identificou outra UC), UC_JA_CONFERIDA,"
                    + " CONFLITO_CONCORRENTE, IMPORTACAO_JA_CONFIRMADA ou IMPORTACAO_DESCARTADA")
    ImportacaoResponse identificarUc(
            @PathVariable long associadoId,
            @PathVariable long ucId,
            @PathVariable long importacaoId,
            @Valid @RequestBody IdentificacaoUcRequest requisicao) {
        importacoes.identificarUc(
                autoria.usuarioAtual(), associadoId, ucId, importacaoId, requisicao.versao(), requisicao.ucImpressa());
        return detalhe(ucId, importacaoId);
    }

    @PostMapping(path = "/importacoes/{importacaoId}/segunda-via", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "registrarSegundaViaFatura",
            summary =
                    "A importação em conflito vira a nova versão (segunda via) da fatura da UC e competência; a"
                            + " anterior fica preservada e a nova, com a conferência pendente (faturas-concessionaria:importar)")
    @ApiResponse(
            responseCode = "409",
            description = "IMPORTACAO_SEM_CONFLITO, UC_DIVERGENTE, UC_NAO_IDENTIFICADA, CONFLITO_CONCORRENTE,"
                    + " IMPORTACAO_JA_CONFIRMADA ou IMPORTACAO_DESCARTADA")
    ImportacaoResponse segundaVia(
            @PathVariable long associadoId,
            @PathVariable long ucId,
            @PathVariable long importacaoId,
            @Valid @RequestBody FaturasApi.VersaoRequest requisicao) {
        importacoes.registrarSegundaVia(autoria.usuarioAtual(), associadoId, ucId, importacaoId, requisicao.versao());
        return detalhe(ucId, importacaoId);
    }

    @PostMapping(path = "/importacoes/{importacaoId}/reprocessamento", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "reprocessarImportacaoFatura",
            summary = "Lê de novo o original guardado da importação em aberto e refaz a extração e a conferência da"
                    + " UC pelo campo (faturas-concessionaria:importar)")
    @ApiResponse(
            responseCode = "409",
            description = "CONFLITO_CONCORRENTE, IMPORTACAO_JA_CONFIRMADA ou IMPORTACAO_DESCARTADA")
    ImportacaoResponse reprocessar(
            @PathVariable long associadoId,
            @PathVariable long ucId,
            @PathVariable long importacaoId,
            @Valid @RequestBody FaturasApi.VersaoRequest requisicao) {
        importacoes.reprocessar(autoria.usuarioAtual(), associadoId, ucId, importacaoId, requisicao.versao());
        return detalhe(ucId, importacaoId);
    }

    @PostMapping(path = "/importacoes/{importacaoId}/descarte", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "descartarImportacaoFatura",
            summary = "Encerra a importação em aberto sem registrar fatura; o original é preservado"
                    + " (faturas-concessionaria:importar)")
    @ApiResponse(
            responseCode = "409",
            description = "CONFLITO_CONCORRENTE, IMPORTACAO_JA_CONFIRMADA ou IMPORTACAO_DESCARTADA")
    ImportacaoResponse descartar(
            @PathVariable long associadoId,
            @PathVariable long ucId,
            @PathVariable long importacaoId,
            @Valid @RequestBody DescarteRequest requisicao) {
        importacoes.descartar(
                autoria.usuarioAtual(), associadoId, ucId, importacaoId, requisicao.versao(), requisicao.motivo());
        return detalhe(ucId, importacaoId);
    }

    /**
     * Arquivo original, em streaming do armazenamento privado. Cabeçalhos impedem interpretar o conteúdo
     * como outra coisa: tipo fixo, {@code nosniff}, CSP restritiva e nome higienizado.
     */
    @GetMapping(path = "/importacoes/{importacaoId}/arquivo", produces = MediaType.ALL_VALUE)
    @Operation(
            operationId = "arquivoImportacaoFatura",
            summary = "PDF original da importação (faturas-concessionaria:consultar)")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(
            responseCode = "404",
            description = "UC_NAO_ENCONTRADA, IMPORTACAO_NAO_ENCONTRADA ou ARQUIVO_NAO_ENCONTRADO")
    void arquivo(
            @PathVariable long associadoId,
            @PathVariable long ucId,
            @PathVariable long importacaoId,
            @RequestParam(defaultValue = "false") boolean download,
            HttpServletResponse resposta)
            throws IOException {
        consulta.uc(associadoId, ucId);
        ConsultaFaturas.Arquivo arquivo = consulta.arquivo(ucId, importacaoId);
        ArmazenamentoObjetos.Objeto objeto = consulta.abrir(arquivo)
                .orElseThrow(() -> FalhaFaturas.naoEncontrado(
                        "ARQUIVO_NAO_ENCONTRADO", "O arquivo original não foi encontrado no armazenamento."));
        try (objeto) {
            resposta.setStatus(HttpStatus.OK.value());
            resposta.setContentType(MediaType.APPLICATION_PDF_VALUE);
            if (objeto.tamanho() >= 0) {
                resposta.setContentLengthLong(objeto.tamanho());
            }
            resposta.setHeader("X-Content-Type-Options", "nosniff");
            resposta.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
            resposta.setHeader(
                    "Content-Security-Policy", "default-src 'none'; object-src 'self'; frame-ancestors 'self'");
            resposta.setHeader(
                    HttpHeaders.CONTENT_DISPOSITION,
                    (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                            .filename(arquivo.nome(), StandardCharsets.UTF_8)
                            .build()
                            .toString());
            try (InputStream entrada = objeto.conteudo();
                    OutputStream saida = resposta.getOutputStream()) {
                entrada.transferTo(saida);
            }
        }
    }

    // ------------------------------------------------------------------ apoio

    private ImportacaoResponse detalhe(long ucId, long importacaoId) {
        Importacao importacao = consulta.importacao(ucId, importacaoId);
        ImportacaoResumo resumo = importacao.resumo();
        Fatura registrada = resumo.faturaId() == null
                ? null
                : consulta.fatura(ucId, resumo.faturaId()).orElse(null);
        Fatura emConflito = resumo.faturaConflitoId() == null || resumo.faturaId() != null
                ? null
                : consulta.fatura(ucId, resumo.faturaConflitoId()).orElse(null);
        Set<Long> autores = new HashSet<>();
        autores.add(resumo.criadoPor());
        if (importacao.encerradoPor() != null) {
            autores.add(importacao.encerradoPor());
        }
        importacao.eventos().forEach(e -> autores.add(e.autorId()));
        if (registrada != null) {
            autores.add(registrada.registradaPor());
        }
        if (emConflito != null) {
            autores.add(emConflito.registradaPor());
        }
        if (importacao.identificacaoUc() != null) {
            autores.add(importacao.identificacaoUc().informadaPor());
        }
        Map<Long, String> nomes = autoria.nomes(autores);
        return new ImportacaoResponse(
                resumo(resumo, nomes),
                importacao.versao(),
                importacao.leitura().name(),
                importacao.ucDocumento(),
                importacao.identificacaoUc() == null
                        ? null
                        : new IdentificacaoUcResponse(
                                importacao.identificacaoUc().ucInformada(),
                                autor(importacao.identificacaoUc().informadaPor(), nomes),
                                importacao.identificacaoUc().informadaEm()),
                DadosResponse.de(importacao.extraidos()),
                importacao.pendencias(),
                DadosResponse.de(importacao.conferidos()),
                registrada == null ? null : fatura(registrada, nomes),
                emConflito == null ? null : fatura(emConflito, nomes),
                importacao.divergencias().stream()
                        .map(d -> new DivergenciaResponse(d.campo(), d.existente(), d.importado()))
                        .toList(),
                importacao.motivoDescarte(),
                importacao.encerradoEm(),
                importacao.encerradoPor() == null ? null : autor(importacao.encerradoPor(), nomes),
                importacao.eventos().stream()
                        .map(e -> new EventoResponse(e.tipo().name(), e.ocorridoEm(), autor(e.autorId(), nomes)))
                        .toList());
    }

    static FaturaResponse fatura(Fatura f, Map<Long, String> nomes) {
        return new FaturaResponse(
                f.id(),
                f.identificador(),
                DadosResponse.de(f.dados()),
                f.origem(),
                f.importacaoId(),
                f.nomeArquivo(),
                f.registradaEm(),
                autor(f.registradaPor(), nomes),
                f.origemRegistro().name(),
                f.versaoDocumento(),
                f.vigente(),
                f.conferencia().name(),
                f.conferidaEm(),
                f.conferidaPor() == null ? null : autor(f.conferidaPor(), nomes),
                f.versao());
    }

    private static ImportacaoResumoResponse resumo(ImportacaoResumo i, Map<Long, String> nomes) {
        return new ImportacaoResumoResponse(
                i.id(),
                i.situacao().name(),
                i.nomeArquivo(),
                i.tamanho(),
                i.paginas(),
                i.ucNoDocumento().name(),
                i.ucInformadaManualmente(),
                i.faturaId(),
                i.faturaConflitoId(),
                i.criadoEm(),
                autor(i.criadoPor(), nomes));
    }

    private static AutorResponse autor(long id, Map<Long, String> nomes) {
        return new AutorResponse(id, nomes.getOrDefault(id, "Usuário " + id));
    }
}

package br.com.emconta.documentos.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.documentos.CampoDocumento;
import br.com.emconta.documentos.nucleo.Bloco;
import br.com.emconta.documentos.nucleo.FalhaDocumento;
import br.com.emconta.documentos.nucleo.ModelosDocumento;
import br.com.emconta.documentos.nucleo.ModelosDocumento.FiltroSituacao;
import br.com.emconta.documentos.nucleo.ModelosDocumento.Modelo;
import br.com.emconta.documentos.nucleo.ModelosDocumento.Resumo;
import br.com.emconta.documentos.nucleo.ModelosDocumento.Tipo;
import br.com.emconta.documentos.nucleo.ModelosDocumento.Versao;
import br.com.emconta.documentos.nucleo.PreviaDocumento;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Modelos de documento, versões, catálogo de campos e prévia em PDF. Permissões na SecurityConfiguration. */
@RestController
@RequestMapping(path = "/api/v1/documentos", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Documentos", description = "Modelos de documento, versões e prévia")
class DocumentosController {

    @Schema(name = "CampoDocumento")
    record CampoResponse(
            @Schema(requiredMode = REQUIRED, example = "nome")
            String chave,

            @Schema(requiredMode = REQUIRED) String rotulo,
            @Schema(requiredMode = REQUIRED) String origem,

            @Schema(requiredMode = REQUIRED, description = "Rótulo do grupo")
            String grupo,

            @Schema(requiredMode = REQUIRED, description = "Só os do grupo de UCs entram na tabela de UCs")
            boolean daTabelaDeUcs,

            @Schema(requiredMode = REQUIRED, description = "Valor fictício da prévia")
            String exemplo) {}

    @Schema(name = "BlocoDocumento", description = "TITULO e PARAGRAFO usam texto; UCS usa colunas")
    record BlocoDto(
            @Schema(requiredMode = REQUIRED) Bloco.Tipo tipo,

            @Schema(description = "Texto com campos {{chave}}")
            String texto,

            @Schema(description = "Chaves dos campos de cada coluna da tabela de UCs")
            List<String> colunas) {

        Bloco bloco() {
            return new Bloco(tipo, texto, colunas);
        }

        static BlocoDto de(Bloco b) {
            return new BlocoDto(b.tipo(), b.texto(), b.colunas());
        }
    }

    @Schema(name = "AutorDocumento")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "ModeloDocumentoResumo")
    record ResumoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) Tipo tipo,

            @Schema(description = "Só no aviso de inadimplência: qual aviso da régua; ausente = não informado")
            ModelosDocumento.TipoAviso tipoAviso,

            @Schema(description = "Número da versão disponível; ausente = nenhuma")
            Integer versaoDisponivel,

            @Schema(description = "Número do rascunho; ausente = nenhum")
            Integer versaoRascunho,

            @Schema(requiredMode = REQUIRED) Instant atualizadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse atualizadoPor,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "VersaoModeloDocumento")
    record VersaoResponse(
            @Schema(requiredMode = REQUIRED) int numero,
            @Schema(requiredMode = REQUIRED) ModelosDocumento.Situacao situacao,
            @Schema(requiredMode = REQUIRED) List<BlocoDto> blocos,
            String nota,
            @Schema(requiredMode = REQUIRED) Instant atualizadoEm,
            @Schema(requiredMode = REQUIRED) AutorResponse atualizadoPor,
            Instant disponibilizadoEm,
            AutorResponse disponibilizadoPor,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "Campos {{chave}} fora do catálogo; barram a disponibilização")
            List<String> camposNaoReconhecidos,

            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "ModeloDocumento")
    record ModeloResponse(
            @Schema(requiredMode = REQUIRED) ResumoResponse modelo,

            @Schema(requiredMode = REQUIRED, description = "Da mais recente à mais antiga")
            List<VersaoResponse> versoes) {}

    @Schema(name = "PaginaModelosDocumento")
    record PaginaResponse(
            @Schema(requiredMode = REQUIRED) List<ResumoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas) {}

    @Schema(name = "NovoModeloDocumentoRequest")
    record NovoModeloRequest(
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) Tipo tipo,

            @Schema(description = "Obrigatório no aviso de inadimplência (qual aviso da régua); proibido nos demais")
            ModelosDocumento.TipoAviso tipoAviso) {}

    @Schema(name = "RenomearModeloDocumentoRequest")
    record RenomearRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) String nome,

            @Schema(description = "Só no aviso de inadimplência: troca o aviso da régua; ausente = mantém")
            ModelosDocumento.TipoAviso tipoAviso) {}

    @Schema(name = "RascunhoModeloDocumentoRequest", description = "versao: a do rascunho")
    record RascunhoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) List<BlocoDto> blocos) {}

    @Schema(name = "DisponibilizacaoModeloDocumentoRequest", description = "versao: a do rascunho")
    record DisponibilizacaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao, String nota) {}

    @Schema(name = "PreviaDocumentoRequest", description = "Prévia de um texto ainda não salvo")
    record PreviaRequest(
            @Schema(requiredMode = REQUIRED) String titulo,
            @Schema(requiredMode = REQUIRED) List<BlocoDto> blocos) {}

    private final ModelosDocumento modelos;
    private final PreviaDocumento previa;
    private final Autoria autoria;

    DocumentosController(ModelosDocumento modelos, PreviaDocumento previa, Autoria autoria) {
        this.modelos = modelos;
        this.previa = previa;
        this.autoria = autoria;
    }

    @GetMapping("/campos")
    @Operation(operationId = "camposDocumento", summary = "Catálogo de campos dinâmicos (documentos:consultar)")
    List<CampoResponse> campos() {
        return Arrays.stream(CampoDocumento.values())
                .map(c -> new CampoResponse(
                        c.chave(),
                        c.rotulo(),
                        c.origem(),
                        c.grupo().rotulo(),
                        c.grupo() == CampoDocumento.Grupo.UCS,
                        c.exemplo()))
                .toList();
    }

    @GetMapping("/modelos")
    @Operation(
            operationId = "listarModelosDocumento",
            summary = "Modelos por nome, tipo e situação (documentos:consultar)")
    PaginaResponse listar(
            @RequestParam(required = false) String busca,
            @RequestParam(required = false) Tipo tipo,
            @RequestParam(required = false) FiltroSituacao situacao,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanho) {
        Page<Resumo> page = modelos.listar(busca, tipo, situacao, pagina, tamanho);
        Map<Long, String> nomes = autoria.nomes(
                page.getContent().stream().map(Resumo::atualizadoPor).toList());
        return new PaginaResponse(
                page.getContent().stream().map(r -> resumo(r, nomes)).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    @PostMapping(path = "/modelos", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "criarModeloDocumento",
            summary = "Cria o modelo com o rascunho v1 em branco (documentos:editar)")
    @ApiResponse(responseCode = "201", description = "Criado")
    @ApiResponse(responseCode = "409", description = "MODELO_JA_CADASTRADO")
    ResponseEntity<ModeloResponse> criar(@RequestBody NovoModeloRequest corpo) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(resposta(modelos.criar(autoria.usuarioAtual(), corpo.nome(), corpo.tipo(), corpo.tipoAviso())));
    }

    @GetMapping("/modelos/{id}")
    @Operation(operationId = "obterModeloDocumento", summary = "Modelo com todas as versões (documentos:consultar)")
    ModeloResponse obter(@PathVariable long id) {
        return resposta(modelos.modelo(id));
    }

    @PutMapping(path = "/modelos/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "renomearModeloDocumento", summary = "Renomeia o modelo (documentos:editar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE ou MODELO_JA_CADASTRADO")
    ModeloResponse renomear(@PathVariable long id, @Valid @RequestBody RenomearRequest corpo) {
        return resposta(modelos.renomear(autoria.usuarioAtual(), id, corpo.versao(), corpo.nome(), corpo.tipoAviso()));
    }

    @PostMapping("/modelos/{id}/rascunho")
    @Operation(
            operationId = "abrirRascunhoModeloDocumento",
            summary =
                    "Abre o rascunho a partir da versão disponível; se já houver, devolve o modelo (documentos:editar)")
    ModeloResponse abrirRascunho(@PathVariable long id) {
        return resposta(modelos.abrirRascunho(autoria.usuarioAtual(), id));
    }

    @PutMapping(path = "/modelos/{id}/rascunho", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "salvarRascunhoModeloDocumento",
            summary = "Salva os blocos do rascunho (documentos:editar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE ou SEM_RASCUNHO")
    ModeloResponse salvarRascunho(@PathVariable long id, @Valid @RequestBody RascunhoRequest corpo) {
        List<Bloco> blocos = corpo.blocos() == null
                ? null
                : corpo.blocos().stream().map(BlocoDto::bloco).toList();
        return resposta(modelos.salvarRascunho(autoria.usuarioAtual(), id, corpo.versao(), blocos));
    }

    @PostMapping(path = "/modelos/{id}/disponibilizacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "disponibilizarModeloDocumento",
            summary = "O rascunho vira a versão disponível; a anterior fica preservada (documentos:disponibilizar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE ou SEM_RASCUNHO")
    @ApiResponse(responseCode = "422", description = "CAMPOS_NAO_RECONHECIDOS (com campos) ou MODELO_VAZIO")
    ModeloResponse disponibilizar(@PathVariable long id, @Valid @RequestBody DisponibilizacaoRequest corpo) {
        return resposta(modelos.disponibilizar(autoria.usuarioAtual(), id, corpo.versao(), corpo.nota()));
    }

    @GetMapping(path = "/modelos/{id}/versoes/{numero}/previa", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(
            operationId = "previaVersaoModeloDocumento",
            summary = "PDF da versão com dados de exemplo; não gera contrato (documentos:consultar)")
    @ApiResponse(responseCode = "200", content = @Content(mediaType = MediaType.APPLICATION_PDF_VALUE))
    ResponseEntity<byte[]> previaVersao(@PathVariable long id, @PathVariable int numero) {
        Modelo modelo = modelos.modelo(id);
        Versao versao = modelos.versao(id, numero);
        return pdf(previa.pdf(modelo.resumo().nome() + " · v" + numero, versao.blocos()));
    }

    @PostMapping(
            path = "/previa",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(
            operationId = "previaDocumento",
            summary = "PDF de um texto ainda não salvo, com dados de exemplo (documentos:consultar)")
    @ApiResponse(responseCode = "200", content = @Content(mediaType = MediaType.APPLICATION_PDF_VALUE))
    ResponseEntity<byte[]> previa(@RequestBody PreviaRequest corpo) {
        List<Bloco> blocos = corpo.blocos() == null
                ? null
                : corpo.blocos().stream().map(BlocoDto::bloco).toList();
        String titulo = corpo.titulo() == null || corpo.titulo().isBlank()
                ? "Prévia"
                : corpo.titulo().strip();
        return pdf(previa.pdf(titulo.length() > 200 ? titulo.substring(0, 200) : titulo, Bloco.validar(blocos)));
    }

    private static ResponseEntity<byte[]> pdf(byte[] conteudo) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"previa.pdf\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(conteudo);
    }

    private ModeloResponse resposta(Modelo m) {
        Set<Long> autores = new HashSet<>();
        autores.add(m.resumo().atualizadoPor());
        m.versoes().forEach(v -> {
            autores.add(v.atualizadoPor());
            if (v.disponibilizadoPor() != null) {
                autores.add(v.disponibilizadoPor());
            }
        });
        Map<Long, String> nomes = autoria.nomes(autores);
        return new ModeloResponse(
                resumo(m.resumo(), nomes),
                m.versoes().stream()
                        .map(v -> new VersaoResponse(
                                v.numero(),
                                v.situacao(),
                                v.blocos().stream().map(BlocoDto::de).toList(),
                                v.nota(),
                                v.atualizadoEm(),
                                autor(v.atualizadoPor(), nomes),
                                v.disponibilizadoEm(),
                                v.disponibilizadoPor() == null ? null : autor(v.disponibilizadoPor(), nomes),
                                List.copyOf(Bloco.camposDesconhecidos(v.blocos())),
                                v.versao()))
                        .toList());
    }

    private static ResumoResponse resumo(Resumo r, Map<Long, String> nomes) {
        return new ResumoResponse(
                r.id(),
                r.nome(),
                r.tipo(),
                r.tipoAviso(),
                r.versaoDisponivel(),
                r.versaoRascunho(),
                r.atualizadoEm(),
                autor(r.atualizadoPor(), nomes),
                r.versao());
    }

    private static AutorResponse autor(long id, Map<Long, String> nomes) {
        return new AutorResponse(id, nomes.getOrDefault(id, "Usuário removido"));
    }

    /** Falhas dos documentos em Problem Details com {@code codigo}, {@code campos} e extras. */
    @RestControllerAdvice
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static class Erros {

        @ExceptionHandler(FalhaDocumento.class)
        ResponseEntity<ProblemDetail> falha(FalhaDocumento falha, HttpServletRequest request) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(falha.status(), falha.getMessage());
            problema.setInstance(URI.create(request.getRequestURI()));
            problema.setProperty("codigo", falha.codigo());
            if (falha.campo() != null) {
                problema.setProperty("campos", Map.of(falha.campo(), falha.getMessage()));
            }
            falha.extras().forEach(problema::setProperty);
            return ResponseEntity.status(falha.status())
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(problema);
        }
    }
}

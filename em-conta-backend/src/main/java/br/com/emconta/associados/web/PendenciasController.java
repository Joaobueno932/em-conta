package br.com.emconta.associados.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.cadastro.PendenciasCadastro;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Categoria;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Detalhe;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Pendencia;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Situacao;
import br.com.emconta.associados.web.AssociadosApi.AutorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * Pendências cadastrais (M7, decisões provisórias de 06/12/2026): lista com contagens, detalhe com o tratamento,
 * abertura manual, atribuição, resolução e a correção de CPF/CNPJ, que só existe aqui. As regras automáticas
 * rodam a cada mudança no cadastro; {@code POST /verificacao} confere todos (carga inicial).
 */
@RestController
@RequestMapping(path = "/api/v1/pendencias", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Pendências", description = "Pendências cadastrais dos associados")
class PendenciasController {

    @Schema(name = "AssociadoDaPendencia")
    record AssociadoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"PF", "PJ"})
            String tipo) {}

    @Schema(name = "Pendencia")
    record PendenciaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) AssociadoResponse associado,
            @Schema(requiredMode = REQUIRED) Categoria categoria,
            @Schema(requiredMode = REQUIRED) String descricao,

            @Schema(requiredMode = REQUIRED, description = "Aberta por regra automática (fecha sozinha)")
            boolean automatica,

            @Schema(allowableValues = {"DOCUMENTO_OBRIGATORIO", "SEM_MEIO_DE_CONTATO", "DOCUMENTO_DUPLICADO"})
            String regra,

            @Schema(description = "Tipo de documento faltante ou id do outro associado da duplicidade")
            String referencia,

            @Schema(requiredMode = REQUIRED) Situacao situacao,
            AutorResponse responsavel,
            @Schema(requiredMode = REQUIRED) Instant identificadaEm,

            @Schema(description = "Ausente: identificada pelo sistema")
            AutorResponse identificadaPor,

            Instant resolvidaEm,

            @Schema(description = "Ausente com resolvidaEm: resolvida pelo sistema")
            AutorResponse resolvidaPor,

            String resolucao,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "ContagensPendencias", description = "Pendências em aberto, sem os filtros")
    record ContagensResponse(
            @Schema(requiredMode = REQUIRED) long abertas,
            @Schema(requiredMode = REQUIRED) long associados,
            @Schema(requiredMode = REQUIRED) long documentos,
            @Schema(requiredMode = REQUIRED) long ucs) {}

    @Schema(name = "PaginaPendencias")
    record PaginaResponse(
            @Schema(requiredMode = REQUIRED) List<PendenciaResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas,
            @Schema(requiredMode = REQUIRED) ContagensResponse contagens) {}

    @Schema(name = "EventoPendencia")
    record EventoResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {
                        "IDENTIFICADA",
                        "ATRIBUIDA",
                        "DOCUMENTO_CORRIGIDO",
                        "RESOLVIDA",
                        "RESOLVIDA_PELO_SISTEMA"
                    })
            String tipo,

            String detalhe,
            @Schema(description = "Ausente: o sistema") AutorResponse autor,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "CadastroDuplicidade", description = "Um dos cadastros da duplicidade (documento mascarado)")
    record CadastroResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String documentoMascarado,
            @Schema(requiredMode = REQUIRED) Instant cadastradoEm,
            @Schema(requiredMode = REQUIRED) long ucs) {}

    @Schema(name = "DetalhePendencia")
    record DetalheResponse(
            @Schema(requiredMode = REQUIRED) PendenciaResponse pendencia,
            @Schema(requiredMode = REQUIRED) List<EventoResponse> eventos,

            @Schema(requiredMode = REQUIRED, description = "Só na duplicidade")
            List<CadastroResponse> cadastros) {}

    @Schema(name = "NovaPendenciaRequest")
    record NovaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long associadoId,
            @Schema(requiredMode = REQUIRED) @NotNull Categoria categoria,

            @Schema(requiredMode = REQUIRED, maxLength = 300) @Size(max = 600)
            String descricao,

            Long responsavelId) {}

    @Schema(name = "AtribuicaoPendenciaRequest")
    record AtribuicaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(description = "Ausente: sem responsável")
            Long responsavelId) {}

    @Schema(name = "ResolucaoPendenciaRequest")
    record ResolucaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED, maxLength = 500) @Size(max = 1000)
            String motivo) {}

    @Schema(name = "CorrecaoDocumentoRequest", description = "CPF/CNPJ correto e o motivo")
    record CorrecaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) @Size(max = 30) String documento,

            @Schema(requiredMode = REQUIRED, maxLength = 500) @Size(max = 1000)
            String motivo) {}

    @Schema(name = "VerificacaoPendencias")
    record VerificacaoResponse(
            @Schema(requiredMode = REQUIRED) int associadosConferidos) {}

    private final PendenciasCadastro pendencias;
    private final Autoria autoria;

    PendenciasController(PendenciasCadastro pendencias, Autoria autoria) {
        this.pendencias = pendencias;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(
            operationId = "listarPendencias",
            summary = "Pendências abertas ou resolvidas, com busca (associado ou descrição), filtros e as contagens"
                    + " das abertas (pendencias:consultar)")
    PaginaResponse listar(
            @RequestParam(defaultValue = "ABERTA") Situacao situacao,
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) Long responsavelId,
            @RequestParam(required = false) Long associadoId,
            @RequestParam(required = false) Instant desde,
            @RequestParam(required = false) Instant ate,
            @Schema(description = "identificadaEm, associado, categoria ou resolvidaEm; com - na frente, decrescente")
                    @RequestParam(required = false)
                    String ordem,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanho) {
        PendenciasCadastro.Pagina resultado = pendencias.listar(
                new PendenciasCadastro.Filtro(situacao, busca, categoria, responsavelId, associadoId, desde, ate),
                ordem,
                pagina,
                tamanho);
        var page = resultado.pendencias();
        Map<Long, String> nomes = nomes(page.getContent());
        var c = resultado.contagens();
        return new PaginaResponse(
                page.getContent().stream().map(p -> resposta(p, nomes)).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                new ContagensResponse(c.abertas(), c.associados(), c.documentos(), c.ucs()));
    }

    @GetMapping("/{id}")
    @Operation(operationId = "obterPendencia", summary = "Pendência com o tratamento (pendencias:consultar)")
    @ApiResponse(responseCode = "404", description = "PENDENCIA_NAO_ENCONTRADA")
    DetalheResponse obter(@PathVariable long id) {
        return detalhe(pendencias.detalhe(id));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "abrirPendencia", summary = "Abre uma pendência manual (pendencias:tratar)")
    @ApiResponse(responseCode = "201", description = "Aberta")
    ResponseEntity<DetalheResponse> abrir(@Valid @RequestBody NovaRequest corpo) {
        long id = pendencias.abrirManual(
                autoria.usuarioAtual(),
                corpo.associadoId(),
                corpo.categoria(),
                corpo.descricao(),
                corpo.responsavelId());
        return ResponseEntity.status(HttpStatus.CREATED).body(detalhe(pendencias.detalhe(id)));
    }

    @PostMapping(path = "/{id}/atribuicao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "atribuirPendencia",
            summary = "Atribui (ou tira) o responsável; o novo responsável é avisado (pendencias:tratar)")
    @ApiResponse(responseCode = "409", description = "PENDENCIA_RESOLVIDA ou CONFLITO_CONCORRENTE")
    DetalheResponse atribuir(@PathVariable long id, @Valid @RequestBody AtribuicaoRequest corpo) {
        pendencias.atribuir(autoria.usuarioAtual(), id, corpo.versao(), corpo.responsavelId());
        return detalhe(pendencias.detalhe(id));
    }

    @PostMapping(path = "/{id}/resolucao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "resolverPendencia",
            summary = "Resolve com motivo a pendência manual ou a de documento duplicado (pendencias:tratar)")
    @ApiResponse(
            responseCode = "409",
            description = "PENDENCIA_AUTOMATICA (fecha sozinha quando o cadastro for corrigido), PENDENCIA_RESOLVIDA ou"
                    + " CONFLITO_CONCORRENTE")
    DetalheResponse resolver(@PathVariable long id, @Valid @RequestBody ResolucaoRequest corpo) {
        pendencias.resolver(autoria.usuarioAtual(), id, corpo.versao(), corpo.motivo());
        return detalhe(pendencias.detalhe(id));
    }

    @PostMapping(path = "/{id}/correcao-documento", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "corrigirDocumentoPendencia",
            summary = "Corrige o CPF/CNPJ do associado dentro da pendência de duplicidade ou de cadastro; registra no"
                    + " histórico e resolve a pendência (pendencias:tratar)")
    @ApiResponse(responseCode = "400", description = "DOCUMENTO_INVALIDO ou DADOS_INVALIDOS")
    @ApiResponse(
            responseCode = "409",
            description =
                    "DOCUMENTO_JA_CADASTRADO, CORRECAO_NAO_PERMITIDA, PENDENCIA_RESOLVIDA ou CONFLITO_CONCORRENTE")
    DetalheResponse corrigirDocumento(@PathVariable long id, @Valid @RequestBody CorrecaoRequest corpo) {
        pendencias.corrigirDocumento(autoria.usuarioAtual(), id, corpo.versao(), corpo.documento(), corpo.motivo());
        return detalhe(pendencias.detalhe(id));
    }

    @PostMapping("/verificacao")
    @Operation(
            operationId = "verificarPendencias",
            summary = "Confere as regras automáticas em todos os associados (carga inicial) (pendencias:tratar)")
    VerificacaoResponse verificar() {
        return new VerificacaoResponse(pendencias.verificarTodos());
    }

    private DetalheResponse detalhe(Detalhe d) {
        Set<Long> ids = new HashSet<>();
        coletar(d.pendencia(), ids);
        d.eventos().forEach(e -> {
            if (e.autorId() != null) {
                ids.add(e.autorId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return new DetalheResponse(
                resposta(d.pendencia(), nomes),
                d.eventos().stream()
                        .map(e -> new EventoResponse(
                                e.tipo().name(), e.detalhe(), autor(e.autorId(), nomes), e.ocorridoEm()))
                        .toList(),
                d.cadastros().stream()
                        .map(c -> new CadastroResponse(
                                c.id(), c.nome(), c.documentoMascarado(), c.cadastradoEm(), c.ucs()))
                        .toList());
    }

    private Map<Long, String> nomes(List<Pendencia> lista) {
        Set<Long> ids = new HashSet<>();
        lista.forEach(p -> coletar(p, ids));
        return autoria.nomes(ids);
    }

    private static void coletar(Pendencia p, Set<Long> ids) {
        for (Long id : new Long[] {p.responsavelId(), p.identificadaPor(), p.resolvidaPor()}) {
            if (id != null) {
                ids.add(id);
            }
        }
    }

    private static AutorResponse autor(Long id, Map<Long, String> nomes) {
        return id == null ? null : new AutorResponse(id, nomes.getOrDefault(id, "—"));
    }

    private static PendenciaResponse resposta(Pendencia p, Map<Long, String> nomes) {
        return new PendenciaResponse(
                p.id(),
                new AssociadoResponse(
                        p.associadoId(), p.associadoNome(), p.associadoTipo().name()),
                p.categoria(),
                p.descricao(),
                p.automatica(),
                p.regra() == null ? null : p.regra().name(),
                p.referencia(),
                p.situacao(),
                autor(p.responsavelId(), nomes),
                p.identificadaEm(),
                autor(p.identificadaPor(), nomes),
                p.resolvidaEm(),
                autor(p.resolvidaPor(), nomes),
                p.resolucao(),
                p.versao());
    }
}

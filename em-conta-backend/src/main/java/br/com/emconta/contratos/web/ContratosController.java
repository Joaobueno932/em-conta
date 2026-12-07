package br.com.emconta.contratos.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.contratos.nucleo.ConsultaContratos;
import br.com.emconta.contratos.nucleo.ConsultaContratos.Detalhe;
import br.com.emconta.contratos.nucleo.ConsultaContratos.Resumo;
import br.com.emconta.contratos.nucleo.Contratos;
import br.com.emconta.contratos.nucleo.Contratos.Situacao;
import br.com.emconta.contratos.nucleo.FalhaContrato;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Contratos (M9, decisões provisórias de 06/12/2026): lista, detalhe, documento, candidatos do novo contrato,
 * prévia, criação e envio para assinatura (ordem: associado, depois a Em Conta), reenvio, cancelamento com motivo e
 * a simulação do retorno da assinatura (só com o adaptador falso).
 */
@RestController
@RequestMapping(path = "/api/v1/contratos", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Contratos", description = "Contratos, assinatura eletrônica e cancelamento")
class ContratosController {

    @Schema(name = "AutorContrato")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "ContratoResumo")
    record ResumoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "CT-2026-0001")
            String numero,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ADESAO", "ADITIVO", "CANCELAMENTO"})
            String tipo,

            @Schema(requiredMode = REQUIRED, description = "Nome do modelo")
            String documento,

            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            @Schema(requiredMode = REQUIRED) String associadoTipo,
            @Schema(requiredMode = REQUIRED) Situacao situacao,
            @Schema(requiredMode = REQUIRED) int assinaturas,
            @Schema(requiredMode = REQUIRED) int signatarios,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            Instant concluidoEm,
            @Schema(requiredMode = REQUIRED) long versao) {

        static ResumoResponse de(Resumo r) {
            return new ResumoResponse(
                    r.id(),
                    r.numero(),
                    r.tipo(),
                    r.documento(),
                    r.associadoId(),
                    r.associadoNome(),
                    r.associadoTipo(),
                    r.situacao(),
                    r.assinaturas(),
                    r.signatarios(),
                    r.criadoEm(),
                    r.concluidoEm(),
                    r.versao());
        }
    }

    @Schema(name = "ContagensContratos")
    record ContagensResponse(
            @Schema(requiredMode = REQUIRED) long todos,
            @Schema(requiredMode = REQUIRED) long assinados,
            @Schema(requiredMode = REQUIRED) long aguardando,
            @Schema(requiredMode = REQUIRED) long recusados) {}

    @Schema(name = "PaginaContratos")
    record PaginaResponse(
            @Schema(requiredMode = REQUIRED) List<ResumoResponse> itens,
            @Schema(requiredMode = REQUIRED) int pagina,
            @Schema(requiredMode = REQUIRED) int tamanho,
            @Schema(requiredMode = REQUIRED) long totalItens,
            @Schema(requiredMode = REQUIRED) int totalPaginas,
            @Schema(requiredMode = REQUIRED) ContagensResponse contagens) {}

    @Schema(name = "SignatarioContrato", description = "E-mail mascarado")
    record SignatarioResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) int ordem,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ASSOCIADO", "EM_CONTA"})
            String papel,

            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String email,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"PENDENTE", "ENVIADO", "ASSINADO", "RECUSADO"})
            String situacao,

            Instant enviadoEm,
            Instant assinadoEm,
            Instant recusadoEm,
            String motivoRecusa,
            @Schema(requiredMode = REQUIRED) int lembretes) {}

    @Schema(name = "EventoContrato")
    record EventoResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {
                        "GERADO",
                        "ENVIADO",
                        "FALHA_ENVIO",
                        "LEMBRETE",
                        "ASSINADO",
                        "RECUSADO",
                        "CONCLUIDO",
                        "CANCELADO"
                    })
            String tipo,

            String detalhe,

            @Schema(description = "Ausente: o sistema ou o sistema de assinatura")
            AutorResponse autor,

            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "UcContrato")
    record UcResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String numero,
            String denominacao) {}

    @Schema(name = "Contrato")
    record DetalheResponse(
            @Schema(requiredMode = REQUIRED) ResumoResponse resumo,
            @Schema(requiredMode = REQUIRED) long modeloId,
            @Schema(requiredMode = REQUIRED) int modeloVersao,
            @Schema(requiredMode = REQUIRED) AutorResponse criadoPor,
            Instant enviadoEm,
            Instant canceladoEm,
            AutorResponse canceladoPor,
            String motivoCancelamento,
            String observacaoCancelamento,
            @Schema(requiredMode = REQUIRED) List<SignatarioResponse> signatarios,
            @Schema(requiredMode = REQUIRED) List<UcResponse> ucs,
            @Schema(requiredMode = REQUIRED) List<EventoResponse> eventos,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "O retorno da assinatura pode ser simulado (adaptador falso)")
            boolean simulacao) {}

    @Schema(name = "UcCandidataContrato")
    record UcCandidataResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String numero,
            String denominacao,

            @Schema(requiredMode = REQUIRED, description = "Já está num contrato assinado")
            boolean contratada) {}

    @Schema(name = "CandidatoContrato")
    record CandidatoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String tipo,
            @Schema(requiredMode = REQUIRED) String documentoMascarado,
            @Schema(requiredMode = REQUIRED) boolean temAdesaoAssinada,
            @Schema(requiredMode = REQUIRED) List<UcCandidataResponse> ucs) {}

    @Schema(name = "NovoContratoRequest")
    record NovoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long associadoId,

            @Schema(requiredMode = REQUIRED) @NotEmpty @Size(max = 50)
            List<Long> ucIds,

            @Schema(requiredMode = REQUIRED) @NotNull Long modeloId) {}

    @Schema(name = "CancelamentoContratoRequest")
    record CancelamentoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED, description = "Um de GET /contratos/motivos-cancelamento") @Size(max = 100)
            String motivo,

            @Schema(description = "Obrigatória com o motivo Outro") @Size(max = 1000)
            String observacao) {}

    @Schema(name = "RetornoSimuladoRequest")
    record SimulacaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long signatarioId,
            @Schema(requiredMode = REQUIRED) @NotNull Boolean assinou,
            @Size(max = 300) String motivo) {}

    private final Contratos contratos;
    private final ConsultaContratos consulta;
    private final Autoria autoria;
    private final boolean simulacao;

    ContratosController(
            Contratos contratos,
            ConsultaContratos consulta,
            Autoria autoria,
            br.com.emconta.contratos.assinatura.AssinaturaEletronica assinatura) {
        this.contratos = contratos;
        this.consulta = consulta;
        this.autoria = autoria;
        this.simulacao = assinatura.simulacao();
    }

    @GetMapping
    @Operation(operationId = "listarContratos", summary = "Contratos com contagens (contratos:consultar)")
    PaginaResponse listar(
            @RequestParam(required = false) List<Situacao> situacao,
            @RequestParam(required = false) @Size(max = 100) String busca,
            @Schema(allowableValues = {"ADESAO", "ADITIVO", "CANCELAMENTO"}) @RequestParam(required = false)
                    String tipo,
            @RequestParam(required = false) Long associadoId,
            @RequestParam(required = false) Instant desde,
            @RequestParam(required = false) Instant ate,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanho) {
        ConsultaContratos.Pagina r = consulta.listar(
                new ConsultaContratos.Filtro(situacao, busca, tipo, associadoId, desde, ate), pagina, tamanho);
        var c = r.contagens();
        return new PaginaResponse(
                r.contratos().getContent().stream().map(ResumoResponse::de).toList(),
                r.contratos().getNumber(),
                r.contratos().getSize(),
                r.contratos().getTotalElements(),
                r.contratos().getTotalPages(),
                new ContagensResponse(c.todos(), c.assinados(), c.aguardando(), c.recusados()));
    }

    @GetMapping("/motivos-cancelamento")
    @Operation(operationId = "motivosCancelamentoContrato", summary = "Motivos de cancelamento (contratos:consultar)")
    List<String> motivos() {
        return Contratos.MOTIVOS_CANCELAMENTO;
    }

    @GetMapping("/candidatos")
    @Operation(
            operationId = "candidatosContrato",
            summary = "Associados para o novo contrato, com as UCs e o que já está contratado (contratos:enviar)")
    List<CandidatoResponse> candidatos(@RequestParam @Size(min = 2, max = 100) String busca) {
        return consulta.candidatos(busca).stream()
                .map(c -> new CandidatoResponse(
                        c.id(),
                        c.nome(),
                        c.tipo(),
                        c.documentoMascarado(),
                        c.temAdesaoAssinada(),
                        c.ucs().stream()
                                .map(u -> new UcCandidataResponse(u.id(), u.numero(), u.denominacao(), u.contratada()))
                                .toList()))
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(operationId = "obterContrato", summary = "Contrato com signatários e trilha (contratos:consultar)")
    DetalheResponse obter(@PathVariable long id) {
        return detalhe(consulta.detalhe(id));
    }

    @GetMapping(path = "/{id}/documento", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(operationId = "documentoContrato", summary = "PDF gerado do contrato (contratos:consultar)")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    ResponseEntity<byte[]> documento(@PathVariable long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(contratos.documento(id));
    }

    @PostMapping(
            path = "/previa",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(
            operationId = "previaContrato",
            summary = "Prévia em PDF com os dados reais, sem gravar (contratos:enviar)")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    ResponseEntity<byte[]> previa(@Valid @RequestBody NovoRequest corpo) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .body(contratos.previa(autoria.usuarioAtual(), corpo.associadoId(), corpo.ucIds(), corpo.modeloId()));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "criarContrato",
            summary = "Gera o contrato do modelo disponível e envia ao associado; com falha no sistema de assinatura,"
                    + " fica em RASCUNHO (contratos:enviar)")
    @ApiResponse(responseCode = "201", description = "AGUARDANDO (ou RASCUNHO se o envio falhou)")
    @ApiResponse(responseCode = "422", description = "MODELO_SEM_VERSAO_DISPONIVEL ou ASSOCIADO_SEM_EMAIL")
    ResponseEntity<DetalheResponse> criar(@Valid @RequestBody NovoRequest corpo) {
        long id = contratos.criar(autoria.usuarioAtual(), corpo.associadoId(), corpo.ucIds(), corpo.modeloId());
        return ResponseEntity.status(HttpStatus.CREATED).body(detalhe(consulta.detalhe(id)));
    }

    @PostMapping("/{id}/envio")
    @Operation(operationId = "reenviarContrato", summary = "Reenvia o RASCUNHO para assinatura (contratos:enviar)")
    @ApiResponse(responseCode = "409", description = "CONTRATO_JA_ENVIADO")
    DetalheResponse reenviar(@PathVariable long id) {
        contratos.reenviar(autoria.usuarioAtual(), id);
        return detalhe(consulta.detalhe(id));
    }

    @PostMapping(path = "/{id}/cancelamento", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "cancelarContrato",
            summary = "Cancela a solicitação ainda não concluída, com motivo; Outro exige observação"
                    + " (contratos:cancelar)")
    @ApiResponse(responseCode = "409", description = "CONTRATO_ENCERRADO ou CONFLITO_CONCORRENTE")
    DetalheResponse cancelar(@PathVariable long id, @Valid @RequestBody CancelamentoRequest corpo) {
        contratos.cancelar(autoria.usuarioAtual(), id, corpo.versao(), corpo.motivo(), corpo.observacao());
        return detalhe(consulta.detalhe(id));
    }

    @PostMapping(path = "/{id}/assinaturas/simulacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "simularAssinaturaContrato",
            summary = "Simula o retorno do sistema de assinatura para o signatário da vez (só com o adaptador falso;"
                    + " contratos:enviar)")
    @ApiResponse(responseCode = "404", description = "SIMULACAO_INDISPONIVEL")
    @ApiResponse(responseCode = "409", description = "NAO_E_A_VEZ ou CONTRATO_ENCERRADO")
    DetalheResponse simular(@PathVariable long id, @Valid @RequestBody SimulacaoRequest corpo) {
        contratos.simularRetorno(id, corpo.signatarioId(), corpo.assinou(), corpo.motivo());
        return detalhe(consulta.detalhe(id));
    }

    private DetalheResponse detalhe(Detalhe d) {
        Set<Long> ids = new HashSet<>();
        ids.add(d.criadoPor());
        if (d.canceladoPor() != null) {
            ids.add(d.canceladoPor());
        }
        d.eventos().forEach(e -> {
            if (e.autorId() != null) {
                ids.add(e.autorId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return new DetalheResponse(
                ResumoResponse.de(d.resumo()),
                d.modeloId(),
                d.modeloVersao(),
                autor(d.criadoPor(), nomes),
                d.enviadoEm(),
                d.canceladoEm(),
                d.canceladoPor() == null ? null : autor(d.canceladoPor(), nomes),
                d.motivoCancelamento(),
                d.observacaoCancelamento(),
                d.signatarios().stream()
                        .map(s -> new SignatarioResponse(
                                s.id(),
                                s.ordem(),
                                s.papel(),
                                s.nome(),
                                s.emailMascarado(),
                                s.situacao(),
                                s.enviadoEm(),
                                s.assinadoEm(),
                                s.recusadoEm(),
                                s.motivoRecusa(),
                                s.lembretes()))
                        .toList(),
                d.ucs().stream()
                        .map(u -> new UcResponse(u.id(), u.numero(), u.denominacao()))
                        .toList(),
                d.eventos().stream()
                        .map(e -> new EventoResponse(
                                e.tipo(),
                                e.detalhe(),
                                e.autorId() == null ? null : autor(e.autorId(), nomes),
                                e.ocorridoEm()))
                        .toList(),
                simulacao);
    }

    private static AutorResponse autor(long id, Map<Long, String> nomes) {
        return new AutorResponse(id, nomes.getOrDefault(id, "—"));
    }

    @RestControllerAdvice(assignableTypes = ContratosController.class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static class Erros {

        @ExceptionHandler(FalhaContrato.class)
        ResponseEntity<ProblemDetail> falha(FalhaContrato falha, HttpServletRequest request) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(falha.status(), falha.getMessage());
            problema.setInstance(URI.create(request.getRequestURI()));
            problema.setProperty("codigo", falha.codigo());
            if (falha.campos() != null) {
                problema.setProperty("campos", falha.campos());
            }
            return ResponseEntity.status(falha.status()).body(problema);
        }
    }
}

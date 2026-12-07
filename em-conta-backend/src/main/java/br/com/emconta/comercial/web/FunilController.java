package br.com.emconta.comercial.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.comercial.nucleo.Funil;
import br.com.emconta.comercial.nucleo.Funil.Origem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Funil de vendas (M10, decisões provisórias de 06/12/2026): oportunidades, movimentação pelas etapas, contrato
 * ligado, resultado (perdido ou não se encaixa), tarefas, visão geral e a configuração guardada em tabela. A etapa
 * Associados só vem do contrato assinado.
 */
@RestController
@Tag(name = "Funil", description = "Funil de vendas: oportunidades, etapas, resultado e visão geral")
class FunilController {

    @Schema(name = "AutorOportunidade")
    record AutorResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "EtapaFunil")
    record EtapaResponse(
            @Schema(requiredMode = REQUIRED) String codigo,
            @Schema(requiredMode = REQUIRED) String rotulo,
            @Schema(requiredMode = REQUIRED) int ordem,

            @Schema(requiredMode = REQUIRED, description = "Resultado final: não volta ao funil")
            boolean resultado) {}

    @Schema(name = "ItemFunil", description = "Motivo de perda ou critério de \"não se encaixa\"")
    record ItemResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String rotulo,

            @Schema(requiredMode = REQUIRED, description = "Rótulo na visão geral")
            String rotuloResumo) {}

    @Schema(name = "ConfiguracaoFunil")
    record ConfiguracaoResponse(
            @Schema(requiredMode = REQUIRED) List<EtapaResponse> etapas,
            @Schema(requiredMode = REQUIRED) List<ItemResponse> motivosPerda,
            @Schema(requiredMode = REQUIRED) List<ItemResponse> criterios) {}

    @Schema(name = "TarefaOportunidade")
    record TarefaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String titulo,
            String descricao,
            @Schema(requiredMode = REQUIRED) LocalDate prazo,
            @Schema(requiredMode = REQUIRED) AutorResponse responsavel,
            Instant concluidaEm) {}

    @Schema(name = "EventoOportunidade")
    record EventoResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ETAPA", "NOTA", "ATIVIDADE"})
            String tipo,

            String etapa,
            @Schema(requiredMode = REQUIRED) String texto,
            String corpo,
            @Schema(description = "Ausente: o sistema") AutorResponse autor,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "Oportunidade")
    record OportunidadeResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "OP-0001")
            String codigo,

            @Schema(requiredMode = REQUIRED) String nome,

            @Schema(requiredMode = REQUIRED, description = "Somente dígitos, com DDD")
            String telefone,

            String cpfMascarado,
            String email,
            @Schema(requiredMode = REQUIRED) Origem origem,
            AutorResponse responsavel,

            @Schema(requiredMode = REQUIRED, description = "Código da etapa (ConfiguracaoFunil)")
            String etapa,

            @Schema(requiredMode = REQUIRED) Instant etapaDesde,
            Long motivoPerdaId,
            Long criterioId,

            @Schema(description = "Observação da perda ou evidência do \"não se encaixa\"")
            String resultadoTexto,

            Instant resultadoEm,
            Long contratoId,

            @Schema(description = "Preenchido na conversão (contrato assinado)")
            Long associadoId,

            String pendencia,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) long versao,
            @Schema(requiredMode = REQUIRED) List<TarefaResponse> tarefas,

            @Schema(requiredMode = REQUIRED, description = "Vazio na lista")
            List<EventoResponse> eventos) {}

    @Schema(name = "ResumoFunil", description = "Oportunidades criadas no período")
    record ResumoResponse(
            @Schema(requiredMode = REQUIRED) long entradas,
            @Schema(requiredMode = REQUIRED) long convertidas,
            @Schema(requiredMode = REQUIRED) long abertas,
            @Schema(requiredMode = REQUIRED) long perdidas,
            @Schema(requiredMode = REQUIRED) long naoEncaixam,
            @Schema(requiredMode = REQUIRED) long alcancaramNegociacao,
            @Schema(requiredMode = REQUIRED) long alcancaramPendente,

            @Schema(requiredMode = REQUIRED, description = "Por rótulo do motivo")
            Map<String, Long> perdas,

            @Schema(requiredMode = REQUIRED, description = "Por rótulo de resumo do critério")
            Map<String, Long> naoEncaixa,

            @Schema(requiredMode = REQUIRED, description = "Por código da etapa")
            Map<String, Long> porEtapa) {}

    @Schema(name = "NovaOportunidadeRequest")
    record NovaRequest(
            @Schema(requiredMode = REQUIRED) @Size(max = 400)
            String nome,

            @Schema(requiredMode = REQUIRED) @Size(max = 30) String telefone,
            @Size(max = 30) String cpf,
            @Size(max = 254) String email,
            @Schema(requiredMode = REQUIRED) @NotNull Origem origem,
            Long responsavelId) {}

    @Schema(name = "NegociacaoOportunidadeRequest")
    record NegociacaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(description = "Ausente: mantém o responsável atual")
            Long responsavelId) {}

    @Schema(name = "ContratoOportunidadeRequest")
    record ContratoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED, description = "Contrato gerado em Contratos") @NotNull
            Long contratoId) {}

    @Schema(name = "PerdaOportunidadeRequest")
    record PerdaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) @NotNull Long motivoId,
            @Size(max = 500) String observacao) {}

    @Schema(name = "NaoEncaixaOportunidadeRequest")
    record NaoEncaixaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) @NotNull Long criterioId,

            @Schema(requiredMode = REQUIRED, maxLength = 500) @Size(max = 1000)
            String evidencia) {}

    @Schema(name = "TarefaOportunidadeRequest")
    record TarefaRequest(
            @Schema(requiredMode = REQUIRED) @Size(max = 240)
            String titulo,

            @Size(max = 500) String descricao,
            @Schema(requiredMode = REQUIRED) @NotNull LocalDate prazo,
            @Schema(description = "Ausente: quem cria") Long responsavelId) {}

    private final Funil funil;
    private final Autoria autoria;

    FunilController(Funil funil, Autoria autoria) {
        this.funil = funil;
        this.autoria = autoria;
    }

    @GetMapping(path = "/api/v1/funil/configuracao", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "obterConfiguracaoFunil",
            summary = "Etapas, motivos de perda e critérios de \"não se encaixa\" (funil:consultar)")
    ConfiguracaoResponse configuracao() {
        Funil.Configuracao c = funil.configuracao();
        return new ConfiguracaoResponse(
                c.etapas().stream()
                        .map(e -> new EtapaResponse(e.codigo(), e.rotulo(), e.ordem(), e.resultado()))
                        .toList(),
                c.motivosPerda().stream().map(FunilController::item).toList(),
                c.criterios().stream().map(FunilController::item).toList());
    }

    @GetMapping(path = "/api/v1/funil/resumo", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "resumirFunil",
            summary = "Visão geral das oportunidades criadas no período (funil:consultar)")
    ResumoResponse resumo(
            @RequestParam Instant inicio,
            @RequestParam Instant fim,
            @RequestParam(required = false) Long responsavelId,
            @RequestParam(required = false) Origem origem) {
        Funil.Resumo r = funil.resumo(inicio, fim, responsavelId, origem);
        return new ResumoResponse(
                r.entradas(),
                r.convertidas(),
                r.abertas(),
                r.perdidas(),
                r.naoEncaixam(),
                r.alcancaramNegociacao(),
                r.alcancaramPendente(),
                r.perdas(),
                r.naoEncaixa(),
                r.porEtapa());
    }

    @GetMapping(path = "/api/v1/oportunidades", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "listarOportunidades",
            summary =
                    "Oportunidades (até 500, as mais recentes na etapa primeiro) com busca e filtros (funil:consultar)")
    List<OportunidadeResponse> listar(
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) List<String> etapa,
            @RequestParam(required = false) List<Origem> origem,
            @RequestParam(required = false) List<Long> responsavelId,
            @Schema(
                            allowableValues = {"PENDENTE", "VENCIDA"},
                            description = "Com tarefa aberta ou vencida")
                    @RequestParam(required = false)
                    String tarefas) {
        List<Funil.Oportunidade> lista = funil.listar(new Funil.Filtro(busca, etapa, origem, responsavelId, tarefas));
        Set<Long> ids = new HashSet<>();
        lista.forEach(o -> coletar(o, ids));
        Map<Long, String> nomes = autoria.nomes(ids);
        return lista.stream().map(o -> resposta(o, nomes)).toList();
    }

    @GetMapping(path = "/api/v1/oportunidades/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "obterOportunidade", summary = "Oportunidade com tarefas e histórico (funil:consultar)")
    @ApiResponse(responseCode = "404", description = "OPORTUNIDADE_NAO_ENCONTRADA")
    OportunidadeResponse obter(@PathVariable long id) {
        return detalhe(id);
    }

    @PostMapping(
            path = "/api/v1/oportunidades",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "criarOportunidade",
            summary = "Cria a oportunidade; recusa a duplicidade sem criar nem sobrescrever nada (funil:editar)")
    @ApiResponse(responseCode = "201", description = "Criada")
    @ApiResponse(
            responseCode = "409",
            description = "DUPLICIDADE (associado com o telefone ou o CPF, ou oportunidade aberta com o telefone)")
    ResponseEntity<OportunidadeResponse> criar(@Valid @RequestBody NovaRequest corpo) {
        long id = funil.criar(
                autoria.usuarioAtual(),
                new Funil.Nova(
                        corpo.nome(),
                        corpo.telefone(),
                        corpo.cpf(),
                        corpo.email(),
                        corpo.origem(),
                        corpo.responsavelId()));
        return ResponseEntity.status(HttpStatus.CREATED).body(detalhe(id));
    }

    @PostMapping(
            path = "/api/v1/oportunidades/{id}/negociacao",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "iniciarNegociacao", summary = "Inicia a negociação; exige responsável (funil:editar)")
    @ApiResponse(responseCode = "409", description = "ETAPA_INVALIDA, RESULTADO_FINAL ou CONFLITO_CONCORRENTE")
    OportunidadeResponse negociar(@PathVariable long id, @Valid @RequestBody NegociacaoRequest corpo) {
        funil.iniciarNegociacao(autoria.usuarioAtual(), id, corpo.versao(), corpo.responsavelId());
        return detalhe(id);
    }

    @PostMapping(
            path = "/api/v1/oportunidades/{id}/contrato",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "ligarContratoOportunidade",
            summary = "Liga o contrato gerado em Contratos: a oportunidade passa a Pendente assinatura (funil:editar)")
    @ApiResponse(responseCode = "404", description = "CONTRATO_NAO_ENCONTRADO")
    @ApiResponse(
            responseCode = "409",
            description =
                    "ETAPA_INVALIDA, CONTRATO_ENCERRADO, CONTRATO_JA_LIGADO, RESULTADO_FINAL ou CONFLITO_CONCORRENTE")
    OportunidadeResponse ligarContrato(@PathVariable long id, @Valid @RequestBody ContratoRequest corpo) {
        funil.ligarContrato(autoria.usuarioAtual(), id, corpo.versao(), corpo.contratoId());
        return detalhe(id);
    }

    @PostMapping(
            path = "/api/v1/oportunidades/{id}/perda",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "marcarOportunidadePerdida", summary = "Marca como perdida, com o motivo (funil:editar)")
    @ApiResponse(responseCode = "409", description = "RESULTADO_FINAL ou CONFLITO_CONCORRENTE")
    OportunidadeResponse perder(@PathVariable long id, @Valid @RequestBody PerdaRequest corpo) {
        funil.marcarPerdido(autoria.usuarioAtual(), id, corpo.versao(), corpo.motivoId(), corpo.observacao());
        return detalhe(id);
    }

    @PostMapping(
            path = "/api/v1/oportunidades/{id}/nao-encaixa",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "registrarNaoEncaixa",
            summary = "Registra que não se encaixa, com o critério e a evidência (funil:editar)")
    @ApiResponse(responseCode = "409", description = "RESULTADO_FINAL ou CONFLITO_CONCORRENTE")
    OportunidadeResponse naoEncaixa(@PathVariable long id, @Valid @RequestBody NaoEncaixaRequest corpo) {
        funil.registrarNaoEncaixa(autoria.usuarioAtual(), id, corpo.versao(), corpo.criterioId(), corpo.evidencia());
        return detalhe(id);
    }

    @PostMapping(
            path = "/api/v1/oportunidades/{id}/tarefas",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "criarTarefaOportunidade", summary = "Cria uma tarefa (funil:editar)")
    @ApiResponse(responseCode = "201", description = "Criada")
    ResponseEntity<OportunidadeResponse> criarTarefa(@PathVariable long id, @Valid @RequestBody TarefaRequest corpo) {
        long autor = autoria.usuarioAtual();
        funil.criarTarefa(
                autor,
                id,
                corpo.titulo(),
                corpo.descricao(),
                corpo.prazo(),
                corpo.responsavelId() == null ? autor : corpo.responsavelId());
        return ResponseEntity.status(HttpStatus.CREATED).body(detalhe(id));
    }

    @PostMapping(
            path = "/api/v1/oportunidades/{id}/tarefas/{tarefaId}/conclusao",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "concluirTarefaOportunidade", summary = "Conclui a tarefa (funil:editar)")
    @ApiResponse(responseCode = "404", description = "TAREFA_NAO_ENCONTRADA")
    OportunidadeResponse concluirTarefa(@PathVariable long id, @PathVariable long tarefaId) {
        funil.concluirTarefa(autoria.usuarioAtual(), id, tarefaId);
        return detalhe(id);
    }

    private OportunidadeResponse detalhe(long id) {
        Funil.Oportunidade o = funil.oportunidade(id);
        Set<Long> ids = new HashSet<>();
        coletar(o, ids);
        return resposta(o, autoria.nomes(ids));
    }

    private static void coletar(Funil.Oportunidade o, Set<Long> ids) {
        if (o.responsavelId() != null) {
            ids.add(o.responsavelId());
        }
        o.tarefas().forEach(t -> ids.add(t.responsavelId()));
        o.eventos().forEach(e -> {
            if (e.autorId() != null) {
                ids.add(e.autorId());
            }
        });
    }

    private static OportunidadeResponse resposta(Funil.Oportunidade o, Map<Long, String> nomes) {
        return new OportunidadeResponse(
                o.id(),
                o.codigo(),
                o.nome(),
                o.telefone(),
                o.cpfMascarado(),
                o.email(),
                o.origem(),
                o.responsavelId() == null ? null : autor(o.responsavelId(), nomes),
                o.etapa(),
                o.etapaDesde(),
                o.motivoPerdaId(),
                o.criterioId(),
                o.resultadoTexto(),
                o.resultadoEm(),
                o.contratoId(),
                o.associadoId(),
                o.pendencia(),
                o.criadoEm(),
                o.versao(),
                o.tarefas().stream()
                        .map(t -> new TarefaResponse(
                                t.id(),
                                t.titulo(),
                                t.descricao(),
                                t.prazo(),
                                autor(t.responsavelId(), nomes),
                                t.concluidaEm()))
                        .toList(),
                o.eventos().stream()
                        .map(e -> new EventoResponse(
                                e.tipo(),
                                e.etapa(),
                                e.texto(),
                                e.corpo(),
                                e.autorId() == null ? null : autor(e.autorId(), nomes),
                                e.ocorridoEm()))
                        .toList());
    }

    private static ItemResponse item(Funil.Item i) {
        return new ItemResponse(i.id(), i.rotulo(), i.rotuloResumo());
    }

    private static AutorResponse autor(long id, Map<Long, String> nomes) {
        return new AutorResponse(id, nomes.getOrDefault(id, "—"));
    }

    @RestControllerAdvice(assignableTypes = FunilController.class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static class Erros {

        @ExceptionHandler(Funil.Falha.class)
        ResponseEntity<ProblemDetail> falha(Funil.Falha falha, HttpServletRequest request) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(falha.status(), falha.getMessage());
            problema.setInstance(URI.create(request.getRequestURI()));
            problema.setProperty("codigo", falha.codigo());
            if (falha.campo() != null) {
                problema.setProperty("campos", Map.of(falha.campo(), falha.getMessage()));
            }
            if (falha.extras() != null) {
                falha.extras().forEach(problema::setProperty);
            }
            return ResponseEntity.status(falha.status()).body(problema);
        }
    }
}

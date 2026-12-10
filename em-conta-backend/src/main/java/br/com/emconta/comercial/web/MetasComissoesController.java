package br.com.emconta.comercial.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.comercial.nucleo.Comissoes;
import br.com.emconta.comercial.nucleo.Comissoes.Situacao;
import br.com.emconta.comercial.nucleo.FalhaGestao;
import br.com.emconta.comercial.nucleo.IndicadoresComerciais;
import br.com.emconta.comercial.nucleo.IndicadoresComerciais.Indicador;
import br.com.emconta.comercial.nucleo.MetasComerciais;
import br.com.emconta.comercial.nucleo.MetasComerciais.Alvo;
import br.com.emconta.configuracoes.ParametroSistema;
import br.com.emconta.configuracoes.ParametrosSistema;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Metas comerciais, comissões e o resultado comercial do Dashboard (M13; respostas do responsável de 09/12/2026).
 * Os totais trazem fórmula, fonte e quando foram calculados, e cada um tem o detalhe dos registros (RN-BI-01/05).
 */
@RestController
@Tag(name = "Metas e comissões", description = "Metas por indicador, apuração, comissões e resultado comercial")
class MetasComissoesController {

    @Schema(name = "PessoaComercial")
    record PessoaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome) {}

    @Schema(name = "IndicadorComercial")
    record IndicadorResponse(
            @Schema(requiredMode = REQUIRED) Indicador codigo,
            @Schema(requiredMode = REQUIRED) String rotulo,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"QUANTIDADE", "REAIS", "PERCENTUAL"})
            String unidade,

            @Schema(requiredMode = REQUIRED) String formula,
            @Schema(requiredMode = REQUIRED) String fonte) {}

    @Schema(name = "MetaComercial")
    record MetaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) Alvo alvo,

            @Schema(description = "Ausente na meta da equipe")
            PessoaResponse pessoa,

            @Schema(requiredMode = REQUIRED) Indicador indicador,

            @Schema(requiredMode = REQUIRED, example = "2026-12")
            String competencia,

            @Schema(requiredMode = REQUIRED) BigDecimal valorAlvo,
            @Schema(requiredMode = REQUIRED) Instant atualizadaEm,
            @Schema(requiredMode = REQUIRED) PessoaResponse atualizadaPor,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "NovaMetaComercial")
    record NovaMetaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Alvo alvo,

            @Schema(description = "Obrigatório na meta individual")
            Long usuarioId,

            @Schema(requiredMode = REQUIRED) @NotNull Indicador indicador,

            @Schema(requiredMode = REQUIRED, example = "2026-12") @NotNull @Size(min = 7, max = 7)
            String competencia,

            @Schema(requiredMode = REQUIRED) @NotNull BigDecimal valorAlvo) {}

    @Schema(name = "EdicaoMetaComercial")
    record EdicaoMetaRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) @NotNull BigDecimal valorAlvo) {}

    @Schema(name = "MetaApurada")
    record ApuradaResponse(
            @Schema(requiredMode = REQUIRED) long metaId,
            @Schema(requiredMode = REQUIRED) Alvo alvo,
            PessoaResponse pessoa,
            @Schema(requiredMode = REQUIRED) Indicador indicador,
            @Schema(requiredMode = REQUIRED) String unidade,
            @Schema(requiredMode = REQUIRED) BigDecimal valorAlvo,
            @Schema(requiredMode = REQUIRED) BigDecimal realizado,

            @Schema(requiredMode = REQUIRED, description = "Realizado ÷ alvo × 100, uma casa")
            BigDecimal percentualAtingido,

            @Schema(requiredMode = REQUIRED) String formula,
            @Schema(requiredMode = REQUIRED) String fonte,
            @Schema(requiredMode = REQUIRED) Instant calculadoEm) {}

    @Schema(name = "ApuracaoMetas")
    record ApuracaoResponse(
            @Schema(requiredMode = REQUIRED) String competencia,

            @Schema(requiredMode = REQUIRED, description = "Mês fechado: apuração congelada no fechamento")
            boolean fechada,

            Instant fechadaEm,
            @Schema(requiredMode = REQUIRED) List<ApuradaResponse> metas) {}

    @Schema(name = "RegistroIndicador", description = "Registro que compõe o total do indicador (RN-BI-05)")
    record RegistroResponse(
            @Schema(requiredMode = REQUIRED) String referencia,
            @Schema(requiredMode = REQUIRED) String descricao,
            PessoaResponse pessoa,
            @Schema(requiredMode = REQUIRED) BigDecimal valor,
            LocalDate data,

            @Schema(requiredMode = REQUIRED, description = "Em Conta (sistema) ou histórico importado do GDASH")
            IndicadoresComerciais.Origem origem) {}

    @Schema(name = "DetalheIndicador")
    record DetalheIndicadorResponse(
            @Schema(requiredMode = REQUIRED) IndicadorResponse indicador,
            @Schema(requiredMode = REQUIRED) String competencia,
            @Schema(requiredMode = REQUIRED) BigDecimal total,
            @Schema(requiredMode = REQUIRED) Instant calculadoEm,
            @Schema(requiredMode = REQUIRED) List<RegistroResponse> registros) {}

    @Schema(name = "Comissao")
    record ComissaoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"NORMAL", "AJUSTE"})
            String tipo,

            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,
            @Schema(requiredMode = REQUIRED) PessoaResponse vendedor,
            @Schema(requiredMode = REQUIRED) long cobrancaId,
            @Schema(requiredMode = REQUIRED) String cobrancaCodigo,

            @Schema(description = "No ajuste: a comissão estornada")
            Long comissaoOrigemId,

            @Schema(requiredMode = REQUIRED) Situacao situacao,

            @Schema(description = "Ausente enquanto prevista")
            String competencia,

            @Schema(description = "Principal pago; negativo no ajuste")
            BigDecimal baseValor,

            Integer percentual,
            BigDecimal valor,
            String motivo,
            Instant aprovadaEm,
            PessoaResponse aprovadaPor,
            LocalDate pagaEm,
            String pagamentoReferencia,
            @Schema(requiredMode = REQUIRED) Instant criadaEm,
            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "EventoComissao")
    record EventoResponse(
            @Schema(requiredMode = REQUIRED) String tipo,
            String detalhe,
            @Schema(description = "Ausente: o sistema") PessoaResponse autor,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "DetalheComissao")
    record DetalheComissaoResponse(
            @Schema(requiredMode = REQUIRED) ComissaoResponse comissao,
            @Schema(requiredMode = REQUIRED) List<EventoResponse> eventos) {}

    @Schema(name = "ListaComissoes")
    record ListaComissoesResponse(
            @Schema(requiredMode = REQUIRED) List<ComissaoResponse> itens,

            @Schema(requiredMode = REQUIRED, description = "Soma dos valores apurados, aprovados e pagos da lista")
            BigDecimal total,

            @Schema(description = "Percentual vigente; ausente: parâmetro sem valor, apuração bloqueada")
            Integer percentualVigente) {}

    @Schema(name = "ResumoVendedor")
    record ResumoResponse(
            @Schema(requiredMode = REQUIRED) PessoaResponse vendedor,
            @Schema(requiredMode = REQUIRED) long associados,
            @Schema(requiredMode = REQUIRED) BigDecimal recebido,
            @Schema(requiredMode = REQUIRED) BigDecimal comissao) {}

    @Schema(name = "AprovacaoComissoes")
    record AprovacaoRequest(
            @Schema(requiredMode = REQUIRED, example = "2026-11") @NotNull @Size(min = 7, max = 7)
            String competencia) {}

    @Schema(name = "ResultadoAprovacao")
    record AprovacaoResponse(
            @Schema(requiredMode = REQUIRED) int aprovadas,

            @Schema(requiredMode = REQUIRED, description = "Do próprio aprovador: precisam de outro administrador")
            int aguardandoOutroAprovador,

            @Schema(requiredMode = REQUIRED) boolean mesFechado) {}

    @Schema(name = "PagamentoComissao")
    record PagamentoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,
            @Schema(requiredMode = REQUIRED) @NotNull LocalDate data,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = 120)
            String referencia) {}

    @Schema(name = "EstornoComissao")
    record EstornoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull @Size(max = 300)
            String motivo) {}

    @Schema(name = "ResultadoSincronizacao")
    record SincronizacaoResponse(
            @Schema(requiredMode = REQUIRED) int associadosConferidos) {}

    @Schema(name = "ItemRanking")
    record RankingResponse(
            @Schema(requiredMode = REQUIRED) PessoaResponse pessoa,
            @Schema(requiredMode = REQUIRED) BigDecimal valor) {}

    @Schema(name = "ResultadoComercial", description = "Bloco \"Resultado comercial\" do Dashboard")
    record ResultadoResponse(
            @Schema(requiredMode = REQUIRED) String competencia,
            @Schema(requiredMode = REQUIRED) BigDecimal contratos,

            @Schema(requiredMode = REQUIRED, description = "Recebido na 1ª cobrança")
            BigDecimal recebido,

            @Schema(description = "Meta da equipe em \"Recebido na 1ª cobrança\"; ausente: não cadastrada")
            BigDecimal meta,

            @Schema(requiredMode = REQUIRED) List<RankingResponse> rankingValor,
            @Schema(requiredMode = REQUIRED) List<RankingResponse> rankingQuantidade,
            @Schema(requiredMode = REQUIRED) List<ResumoResponse> comissoes,
            Integer percentualComissao,
            @Schema(requiredMode = REQUIRED) List<IndicadorResponse> indicadores,
            @Schema(requiredMode = REQUIRED) Instant calculadoEm) {}

    private final MetasComerciais metas;
    private final Comissoes comissoes;
    private final IndicadoresComerciais indicadores;
    private final ParametrosSistema parametros;
    private final Autoria autoria;
    private final Clock clock;

    MetasComissoesController(
            MetasComerciais metas,
            Comissoes comissoes,
            IndicadoresComerciais indicadores,
            ParametrosSistema parametros,
            Autoria autoria,
            Clock clock) {
        this.metas = metas;
        this.comissoes = comissoes;
        this.indicadores = indicadores;
        this.parametros = parametros;
        this.autoria = autoria;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ metas

    @GetMapping(path = "/api/v1/metas/indicadores", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listarIndicadoresComerciais", summary = "Catálogo de indicadores (metas:consultar)")
    List<IndicadorResponse> catalogo() {
        return List.of(Indicador.values()).stream()
                .map(MetasComissoesController::indicador)
                .toList();
    }

    @GetMapping(path = "/api/v1/metas", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listarMetas", summary = "Metas do mês (metas:consultar)")
    List<MetaResponse> listarMetas(@RequestParam @Size(min = 7, max = 7) String competencia) {
        List<MetasComerciais.Meta> lista = metas.listar(mes(competencia));
        Set<Long> ids = new HashSet<>();
        lista.forEach(m -> {
            ids.add(m.atualizadaPor());
            if (m.usuarioId() != null) {
                ids.add(m.usuarioId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return lista.stream().map(m -> meta(m, nomes)).toList();
    }

    @PostMapping(
            path = "/api/v1/metas",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "criarMeta", summary = "Cria a meta da equipe ou de uma pessoa (metas:editar)")
    @ApiResponse(responseCode = "201", description = "Criada")
    @ApiResponse(responseCode = "409", description = "META_JA_CADASTRADA ou MES_FECHADO")
    ResponseEntity<MetaResponse> criarMeta(@Valid @RequestBody NovaMetaRequest corpo) {
        MetasComerciais.Meta m = metas.criar(
                autoria.usuarioAtual(),
                corpo.alvo(),
                corpo.usuarioId(),
                corpo.indicador(),
                mes(corpo.competencia()),
                corpo.valorAlvo());
        return ResponseEntity.status(HttpStatus.CREATED).body(meta(m));
    }

    @PutMapping(
            path = "/api/v1/metas/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "editarMeta", summary = "Altera o valor-alvo (metas:editar)")
    @ApiResponse(responseCode = "404", description = "META_NAO_ENCONTRADA")
    @ApiResponse(responseCode = "409", description = "MES_FECHADO ou CONFLITO_CONCORRENTE")
    MetaResponse editarMeta(@PathVariable long id, @Valid @RequestBody EdicaoMetaRequest corpo) {
        return meta(metas.editar(autoria.usuarioAtual(), id, corpo.versao(), corpo.valorAlvo()));
    }

    @DeleteMapping("/api/v1/metas/{id}")
    @Operation(operationId = "excluirMeta", summary = "Exclui a meta de mês aberto (metas:editar)")
    @ApiResponse(responseCode = "204", description = "Excluída")
    @ApiResponse(responseCode = "404", description = "META_NAO_ENCONTRADA")
    @ApiResponse(responseCode = "409", description = "MES_FECHADO ou CONFLITO_CONCORRENTE")
    ResponseEntity<Void> excluirMeta(@PathVariable long id, @RequestParam long versao) {
        metas.excluir(id, versao);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(path = "/api/v1/metas/apuracao", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "apurarMetas",
            summary = "Realizado de cada meta do mês: ao vivo, ou congelado no fechamento (metas:consultar)")
    ApuracaoResponse apuracao(@RequestParam @Size(min = 7, max = 7) String competencia) {
        MetasComerciais.Apuracao a = metas.apuracao(mes(competencia));
        Set<Long> ids = new HashSet<>();
        a.metas().forEach(m -> {
            if (m.usuarioId() != null) {
                ids.add(m.usuarioId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return new ApuracaoResponse(
                a.competencia().toString(),
                a.fechada(),
                a.fechadaEm(),
                a.metas().stream()
                        .map(m -> new ApuradaResponse(
                                m.metaId(),
                                Alvo.valueOf(m.alvo()),
                                m.usuarioId() == null ? null : pessoa(m.usuarioId(), nomes),
                                Indicador.valueOf(m.indicador()),
                                m.unidade(),
                                m.valorAlvo(),
                                m.realizado(),
                                m.percentualAtingido(),
                                m.formula(),
                                m.fonte(),
                                m.calculadoEm()))
                        .toList());
    }

    @GetMapping(path = "/api/v1/metas/apuracao/exportacao", produces = "text/csv")
    @Operation(operationId = "exportarApuracaoMetas", summary = "CSV da apuração das metas do mês (metas:consultar)")
    ResponseEntity<byte[]> exportarApuracao(@RequestParam @Size(min = 7, max = 7) String competencia) {
        ApuracaoResponse a = apuracao(competencia);
        StringBuilder csv = new StringBuilder("competencia;alvo;pessoa;indicador;unidade;alvo_valor;realizado;"
                + "percentual_atingido;situacao_mes;calculado_em\n");
        for (ApuradaResponse m : a.metas()) {
            csv.append(a.competencia())
                    .append(';')
                    .append(m.alvo())
                    .append(';')
                    .append(celula(m.pessoa() == null ? "Equipe" : m.pessoa().nome()))
                    .append(';')
                    .append(celula(m.indicador().rotulo))
                    .append(';')
                    .append(m.unidade())
                    .append(';')
                    .append(decimal(m.valorAlvo()))
                    .append(';')
                    .append(decimal(m.realizado()))
                    .append(';')
                    .append(decimal(m.percentualAtingido()))
                    .append(';')
                    .append(a.fechada() ? "FECHADO" : "ABERTO")
                    .append(';')
                    .append(m.calculadoEm())
                    .append('\n');
        }
        return csv("metas-" + a.competencia() + ".csv", csv);
    }

    @GetMapping(path = "/api/v1/metas/indicadores/{indicador}/detalhe", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "detalharIndicadorComercial",
            summary = "Registros que compõem o total do indicador no mês, da equipe ou de uma pessoa, com recorte por"
                    + " origem (Em Conta ou GDASH) e investidor (metas:consultar)")
    DetalheIndicadorResponse detalhe(
            @PathVariable Indicador indicador,
            @RequestParam @Size(min = 7, max = 7) String competencia,
            @RequestParam(required = false) Long pessoaId,
            @RequestParam(required = false) IndicadoresComerciais.Origem origem,
            @RequestParam(required = false) Long instituicaoId) {
        YearMonth mes = mes(competencia);
        IndicadoresComerciais.Filtro filtro = new IndicadoresComerciais.Filtro(origem, instituicaoId);
        List<IndicadoresComerciais.Registro> registros = indicadores.detalhe(indicador, mes, pessoaId, filtro);
        IndicadoresComerciais.Resultado r = indicadores.calcular(indicador, mes, pessoaId, filtro);
        Set<Long> ids = new HashSet<>();
        registros.forEach(x -> {
            if (x.pessoaId() != null) {
                ids.add(x.pessoaId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return new DetalheIndicadorResponse(
                indicador(indicador),
                mes.toString(),
                r.valor(),
                r.calculadoEm(),
                registros.stream()
                        .map(x -> new RegistroResponse(
                                x.referencia(),
                                x.descricao(),
                                x.pessoaId() == null ? null : pessoa(x.pessoaId(), nomes),
                                x.valor(),
                                x.data(),
                                x.origem()))
                        .toList());
    }

    // ------------------------------------------------------------------ comissões

    @GetMapping(path = "/api/v1/comissoes", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "listarComissoes",
            summary = "Comissões (até 1.000) com filtros de mês, vendedor e situação (comissoes:consultar)")
    ListaComissoesResponse listarComissoes(
            @RequestParam(required = false) @Size(min = 7, max = 7) String competencia,
            @RequestParam(required = false) Long vendedorId,
            @RequestParam(required = false) Situacao situacao) {
        List<Comissoes.Comissao> lista =
                comissoes.listar(competencia == null ? null : mes(competencia), vendedorId, situacao);
        Map<Long, String> nomes = nomes(lista);
        BigDecimal total = lista.stream()
                .filter(c -> c.valor() != null
                        && (c.situacao() == Situacao.APURADA
                                || c.situacao() == Situacao.APROVADA
                                || c.situacao() == Situacao.PAGA))
                .map(Comissoes.Comissao::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ListaComissoesResponse(
                lista.stream().map(c -> comissao(c, nomes)).toList(),
                total,
                parametros.valor(ParametroSistema.COMISSAO_PERCENTUAL).orElse(null));
    }

    @GetMapping(path = "/api/v1/comissoes/exportacao", produces = "text/csv")
    @Operation(operationId = "exportarComissoes", summary = "CSV das comissões do filtro (comissoes:consultar)")
    ResponseEntity<byte[]> exportarComissoes(
            @RequestParam(required = false) @Size(min = 7, max = 7) String competencia,
            @RequestParam(required = false) Long vendedorId,
            @RequestParam(required = false) Situacao situacao) {
        ListaComissoesResponse l = listarComissoes(competencia, vendedorId, situacao);
        StringBuilder csv = new StringBuilder("id;tipo;competencia;associado;vendedor;cobranca;situacao;base;"
                + "percentual;valor;origem;motivo;aprovada_em;paga_em;referencia_pagamento\n");
        for (ComissaoResponse c : l.itens()) {
            csv.append(c.id())
                    .append(';')
                    .append(c.tipo())
                    .append(';')
                    .append(c.competencia() == null ? "" : c.competencia())
                    .append(';')
                    .append(celula(c.associadoNome()))
                    .append(';')
                    .append(celula(c.vendedor().nome()))
                    .append(';')
                    .append(c.cobrancaCodigo())
                    .append(';')
                    .append(c.situacao())
                    .append(';')
                    .append(decimal(c.baseValor()))
                    .append(';')
                    .append(c.percentual() == null ? "" : c.percentual())
                    .append(';')
                    .append(decimal(c.valor()))
                    .append(';')
                    .append(c.comissaoOrigemId() == null ? "" : c.comissaoOrigemId())
                    .append(';')
                    .append(celula(c.motivo()))
                    .append(';')
                    .append(c.aprovadaEm() == null ? "" : c.aprovadaEm())
                    .append(';')
                    .append(c.pagaEm() == null ? "" : c.pagaEm())
                    .append(';')
                    .append(celula(c.pagamentoReferencia()))
                    .append('\n');
        }
        return csv("comissoes" + (competencia == null ? "" : "-" + competencia) + ".csv", csv);
    }

    @GetMapping(path = "/api/v1/comissoes/resumo", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "resumirComissoes",
            summary = "Por vendedor no mês: associados, recebido e comissão, com ajustes (comissoes:consultar)")
    List<ResumoResponse> resumo(@RequestParam @Size(min = 7, max = 7) String competencia) {
        return resumos(mes(competencia));
    }

    @GetMapping(path = "/api/v1/comissoes/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "obterComissao", summary = "Comissão com o histórico (comissoes:consultar)")
    @ApiResponse(responseCode = "404", description = "COMISSAO_NAO_ENCONTRADA")
    DetalheComissaoResponse obterComissao(@PathVariable long id) {
        return detalheComissao(id);
    }

    @PostMapping(path = "/api/v1/comissoes/sincronizacao", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "sincronizarComissoes",
            summary = "Reprocessa as comissões a partir das cobranças; idempotente (comissoes:aprovar)")
    SincronizacaoResponse sincronizar() {
        return new SincronizacaoResponse(comissoes.sincronizarTodos());
    }

    @PostMapping(
            path = "/api/v1/comissoes/aprovacao",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "aprovarComissoes",
            summary = "Aprova as apuradas do mês, menos as do próprio aprovador; sem pendentes, fecha o mês"
                    + " (comissoes:aprovar)")
    @ApiResponse(responseCode = "409", description = "MES_FECHADO")
    AprovacaoResponse aprovar(@Valid @RequestBody AprovacaoRequest corpo) {
        Comissoes.Aprovacao a = comissoes.aprovar(autoria.usuarioAtual(), mes(corpo.competencia()));
        return new AprovacaoResponse(a.aprovadas(), a.aguardandoOutroAprovador(), a.mesFechado());
    }

    @PostMapping(
            path = "/api/v1/comissoes/{id}/pagamento",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "registrarPagamentoComissao", summary = "Registra o pagamento (comissoes:pagar)")
    @ApiResponse(responseCode = "404", description = "COMISSAO_NAO_ENCONTRADA")
    @ApiResponse(responseCode = "409", description = "PAGAMENTO_INVALIDO ou CONFLITO_CONCORRENTE")
    DetalheComissaoResponse pagar(@PathVariable long id, @Valid @RequestBody PagamentoRequest corpo) {
        comissoes.registrarPagamento(autoria.usuarioAtual(), id, corpo.versao(), corpo.data(), corpo.referencia());
        return detalheComissao(id);
    }

    @PostMapping(
            path = "/api/v1/comissoes/{id}/estorno",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "estornarComissao",
            summary = "Estorno manual com motivo; aprovada ou paga vira ajuste negativo no mês aberto"
                    + " (comissoes:aprovar)")
    @ApiResponse(responseCode = "404", description = "COMISSAO_NAO_ENCONTRADA")
    @ApiResponse(responseCode = "409", description = "ESTORNO_INVALIDO, JA_ESTORNADA ou CONFLITO_CONCORRENTE")
    DetalheComissaoResponse estornar(@PathVariable long id, @Valid @RequestBody EstornoRequest corpo) {
        comissoes.estornar(autoria.usuarioAtual(), id, corpo.versao(), corpo.motivo());
        return detalheComissao(id);
    }

    // ------------------------------------------------------------------ resultado comercial (Dashboard)

    @GetMapping(path = "/api/v1/comercial/resultado", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "obterResultadoComercial",
            summary = "Contratos, recebido na 1ª cobrança, meta, rankings e comissões do mês (comissoes:consultar)")
    ResultadoResponse resultado(
            @RequestParam(required = false) @Size(min = 7, max = 7) String competencia,
            @RequestParam(required = false) IndicadoresComerciais.Origem origem,
            @RequestParam(required = false) Long instituicaoId) {
        YearMonth mes = competencia == null
                ? YearMonth.from(LocalDate.ofInstant(clock.instant(), ZoneId.of("America/Campo_Grande")))
                : mes(competencia);
        IndicadoresComerciais.Filtro filtro = new IndicadoresComerciais.Filtro(origem, instituicaoId);
        IndicadoresComerciais.Resultado contratos =
                indicadores.calcular(Indicador.CONTRATOS_ASSINADOS, mes, null, filtro);
        IndicadoresComerciais.Resultado recebido =
                indicadores.calcular(Indicador.RECEBIDO_PRIMEIRA_COBRANCA, mes, null, filtro);
        BigDecimal meta = metas.listar(mes).stream()
                .filter(m -> m.alvo() == Alvo.EQUIPE && m.indicador() == Indicador.RECEBIDO_PRIMEIRA_COBRANCA)
                .map(MetasComerciais.Meta::valorAlvo)
                .findFirst()
                .orElse(null);
        Map<Long, BigDecimal> valor = indicadores.porPessoa(Indicador.RECEBIDO_PRIMEIRA_COBRANCA, mes, filtro);
        Map<Long, BigDecimal> quantidade = indicadores.porPessoa(Indicador.CONTRATOS_ASSINADOS, mes, filtro);
        Set<Long> ids = new HashSet<>(valor.keySet());
        ids.addAll(quantidade.keySet());
        Map<Long, String> nomes = autoria.nomes(ids);
        return new ResultadoResponse(
                mes.toString(),
                contratos.valor(),
                recebido.valor(),
                meta,
                ranking(valor, nomes),
                ranking(quantidade, nomes),
                resumos(mes),
                parametros.valor(ParametroSistema.COMISSAO_PERCENTUAL).orElse(null),
                List.of(indicador(Indicador.CONTRATOS_ASSINADOS), indicador(Indicador.RECEBIDO_PRIMEIRA_COBRANCA)),
                recebido.calculadoEm());
    }

    // ------------------------------------------------------------------ auxiliares

    private List<ResumoResponse> resumos(YearMonth mes) {
        List<Comissoes.ResumoVendedor> lista = comissoes.resumo(mes);
        Map<Long, String> nomes = autoria.nomes(
                lista.stream().map(Comissoes.ResumoVendedor::vendedorId).collect(java.util.stream.Collectors.toSet()));
        return lista.stream()
                .map(r -> new ResumoResponse(pessoa(r.vendedorId(), nomes), r.associados(), r.recebido(), r.comissao()))
                .toList();
    }

    private static List<RankingResponse> ranking(Map<Long, BigDecimal> valores, Map<Long, String> nomes) {
        return valores.entrySet().stream()
                .filter(e -> e.getKey() != null)
                .sorted(Map.Entry.<Long, BigDecimal>comparingByValue(Comparator.reverseOrder()))
                .map(e -> new RankingResponse(pessoa(e.getKey(), nomes), e.getValue()))
                .toList();
    }

    private DetalheComissaoResponse detalheComissao(long id) {
        Comissoes.Comissao c = comissoes.obter(id);
        List<Comissoes.Evento> eventos = comissoes.eventos(id);
        Set<Long> ids = new HashSet<>();
        coletar(c, ids);
        eventos.forEach(e -> {
            if (e.autorId() != null) {
                ids.add(e.autorId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(ids);
        return new DetalheComissaoResponse(
                comissao(c, nomes),
                eventos.stream()
                        .map(e -> new EventoResponse(
                                e.tipo(),
                                e.detalhe(),
                                e.autorId() == null ? null : pessoa(e.autorId(), nomes),
                                e.ocorridoEm()))
                        .toList());
    }

    private Map<Long, String> nomes(List<Comissoes.Comissao> lista) {
        Set<Long> ids = new HashSet<>();
        lista.forEach(c -> coletar(c, ids));
        return autoria.nomes(ids);
    }

    private static void coletar(Comissoes.Comissao c, Set<Long> ids) {
        ids.add(c.vendedorId());
        if (c.aprovadaPor() != null) {
            ids.add(c.aprovadaPor());
        }
    }

    private static ComissaoResponse comissao(Comissoes.Comissao c, Map<Long, String> nomes) {
        return new ComissaoResponse(
                c.id(),
                c.tipo(),
                c.associadoId(),
                c.associadoNome(),
                pessoa(c.vendedorId(), nomes),
                c.cobrancaId(),
                c.cobrancaCodigo(),
                c.comissaoOrigemId(),
                c.situacao(),
                c.competencia() == null ? null : c.competencia().toString(),
                c.baseValor(),
                c.percentual(),
                c.valor(),
                c.motivo(),
                c.aprovadaEm(),
                c.aprovadaPor() == null ? null : pessoa(c.aprovadaPor(), nomes),
                c.pagaEm(),
                c.pagamentoReferencia(),
                c.criadaEm(),
                c.versao());
    }

    private MetaResponse meta(MetasComerciais.Meta m) {
        Set<Long> ids = new HashSet<>(Set.of(m.atualizadaPor()));
        if (m.usuarioId() != null) {
            ids.add(m.usuarioId());
        }
        return meta(m, autoria.nomes(ids));
    }

    private static MetaResponse meta(MetasComerciais.Meta m, Map<Long, String> nomes) {
        return new MetaResponse(
                m.id(),
                m.alvo(),
                m.usuarioId() == null ? null : pessoa(m.usuarioId(), nomes),
                m.indicador(),
                m.competencia().toString(),
                m.valorAlvo(),
                m.atualizadaEm(),
                pessoa(m.atualizadaPor(), nomes),
                m.versao());
    }

    private static IndicadorResponse indicador(Indicador i) {
        return new IndicadorResponse(i, i.rotulo, i.unidade.name(), i.formula, i.fonte);
    }

    private static PessoaResponse pessoa(long id, Map<Long, String> nomes) {
        return new PessoaResponse(id, nomes.getOrDefault(id, "—"));
    }

    private static YearMonth mes(String texto) {
        try {
            return YearMonth.parse(texto);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new MesInvalido();
        }
    }

    private static ResponseEntity<byte[]> csv(String arquivo, StringBuilder conteudo) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + arquivo + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(conteudo.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String decimal(BigDecimal v) {
        return v == null ? "" : v.toPlainString().replace('.', ',');
    }

    /** Aspas e proteção contra fórmula em planilha. */
    private static String celula(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.matches("^[=+\\-@].*") ? "'" + texto : texto;
        return "\"" + t.replace("\"", "\"\"") + "\"";
    }

    static class MesInvalido extends RuntimeException {
        MesInvalido() {
            super("Informe o mês no formato AAAA-MM.", null, false, false);
        }
    }

    @RestControllerAdvice(assignableTypes = MetasComissoesController.class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static class Erros {

        @ExceptionHandler(FalhaGestao.class)
        ResponseEntity<ProblemDetail> falha(FalhaGestao falha, HttpServletRequest request) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(falha.status(), falha.getMessage());
            problema.setInstance(URI.create(request.getRequestURI()));
            problema.setProperty("codigo", falha.codigo());
            if (falha.campo() != null) {
                problema.setProperty("campos", Map.of(falha.campo(), falha.getMessage()));
            }
            return ResponseEntity.status(falha.status()).body(problema);
        }

        @ExceptionHandler(MesInvalido.class)
        ResponseEntity<ProblemDetail> mes(MesInvalido falha, HttpServletRequest request) {
            ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, falha.getMessage());
            problema.setInstance(URI.create(request.getRequestURI()));
            problema.setProperty("codigo", "DADOS_INVALIDOS");
            problema.setProperty("campos", Map.of("competencia", falha.getMessage()));
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problema);
        }
    }
}

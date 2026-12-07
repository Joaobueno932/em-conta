package br.com.emconta.atendimento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.atendimento.nucleo.IndicadoresAtendimento;
import br.com.emconta.atendimento.nucleo.IndicadoresAtendimento.AoVivo;
import br.com.emconta.atendimento.nucleo.IndicadoresAtendimento.Atendente;
import br.com.emconta.atendimento.nucleo.IndicadoresAtendimento.Contagem;
import br.com.emconta.atendimento.nucleo.IndicadoresAtendimento.Desempenho;
import br.com.emconta.atendimento.nucleo.IndicadoresAtendimento.NaFila;
import br.com.emconta.atendimento.nucleo.IndicadoresAtendimento.Periodo;
import br.com.emconta.atendimento.nucleo.IndicadoresAtendimento.Tempos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Indicadores do Dashboard do atendimento (atendimento:consultar-indicadores). Tempos em segundos, corridos, sem
 * horário comercial; as definições estão em {@link IndicadoresAtendimento}.
 */
@RestController
@RequestMapping(path = "/api/v1/atendimento/indicadores", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Atendimento", description = "Atendimento pelo WhatsApp")
class IndicadoresController {

    @Schema(name = "ContagemIndicador", description = "Quantidade por setor ou etiqueta; id ausente = sem setor")
    record ContagemResponse(
            Long id,
            String nome,
            @Schema(requiredMode = REQUIRED) long quantidade) {
        static List<ContagemResponse> de(List<Contagem> lista) {
            return lista.stream()
                    .map(c -> new ContagemResponse(c.id(), c.nome(), c.quantidade()))
                    .toList();
        }
    }

    @Schema(name = "TemposAtendimento", description = "Médias em segundos; ausente = sem dado no período")
    record TemposResponse(
            @Schema(description = "Da entrada na fila até a primeira atribuição")
            Long esperaMedia,

            @Schema(description = "Da primeira atribuição até a primeira mensagem do atendente")
            Long primeiraRespostaMedia,

            @Schema(
                    description = "Média dos intervalos entre cada mensagem do cliente (depois da atribuição) e a"
                            + " próxima mensagem do atendente")
            Long respostaMedia,

            @Schema(description = "Da primeira atribuição até o encerramento")
            Long duracaoMedia) {
        static TemposResponse de(Tempos t) {
            return new TemposResponse(t.esperaMedia(), t.primeiraRespostaMedia(), t.respostaMedia(), t.duracaoMedia());
        }
    }

    @Schema(name = "AtendenteAoVivo")
    record AtendenteResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"DISPONIVEL", "AUSENTE", "OCUPADO"})
            String presenca,

            @Schema(requiredMode = REQUIRED) long emAndamento,

            @Schema(description = "Atribuição do atendimento em andamento mais antigo")
            Instant maisAntigoDesde) {}

    @Schema(name = "NaFila")
    record NaFilaResponse(
            @Schema(requiredMode = REQUIRED) long atendimentoId,
            @Schema(requiredMode = REQUIRED) String contato,
            String setor,
            @Schema(requiredMode = REQUIRED) long esperaSegundos) {}

    @Schema(name = "IndicadoresAoVivo")
    record AoVivoResponse(
            @Schema(requiredMode = REQUIRED) Instant calculadoEm,
            @Schema(requiredMode = REQUIRED) long emEspera,
            @Schema(requiredMode = REQUIRED) long emAndamento,

            @Schema(description = "Espera média de quem está na fila agora, em segundos")
            Long esperaMedia,

            Long esperaMaxima,

            @Schema(requiredMode = REQUIRED, description = "Médias dos encerrados hoje")
            TemposResponse hoje,

            @Schema(requiredMode = REQUIRED) List<ContagemResponse> esperaPorSetor,
            @Schema(requiredMode = REQUIRED) List<ContagemResponse> andamentoPorSetor,
            @Schema(requiredMode = REQUIRED) List<ContagemResponse> abertosPorEtiqueta,

            @Schema(requiredMode = REQUIRED, description = "24 posições, hora de abertura no fuso de negócio")
            List<Long> abertosHojePorHora,

            @Schema(requiredMode = REQUIRED) List<AtendenteResponse> equipe,

            @Schema(requiredMode = REQUIRED, description = "Os 5 há mais tempo na fila")
            List<NaFilaResponse> maiorEspera,

            @Schema(requiredMode = REQUIRED, example = "America/Campo_Grande")
            String fuso) {}

    @Schema(name = "DesempenhoAtendente")
    record DesempenhoResponse(
            @Schema(requiredMode = REQUIRED) long atendenteId,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) long finalizados,
            @Schema(requiredMode = REQUIRED) TemposResponse tempos) {}

    @Schema(name = "IndicadoresPeriodo", description = "Atendimentos encerrados no período")
    record PeriodoResponse(
            @Schema(requiredMode = REQUIRED) LocalDate de,
            @Schema(requiredMode = REQUIRED) LocalDate ate,
            @Schema(requiredMode = REQUIRED) long finalizados,
            @Schema(requiredMode = REQUIRED) TemposResponse tempos,

            @Schema(requiredMode = REQUIRED, description = "24 posições, pela hora de abertura")
            List<Long> finalizadosPorHoraDeAbertura,

            @Schema(requiredMode = REQUIRED) List<ContagemResponse> porSetor,
            @Schema(requiredMode = REQUIRED) List<ContagemResponse> porEtiqueta,
            @Schema(requiredMode = REQUIRED) List<DesempenhoResponse> desempenho,
            @Schema(requiredMode = REQUIRED) String fuso) {}

    private final IndicadoresAtendimento indicadores;

    IndicadoresController(IndicadoresAtendimento indicadores) {
        this.indicadores = indicadores;
    }

    @GetMapping("/ao-vivo")
    @Operation(operationId = "indicadoresAoVivo", summary = "Fila e equipe agora, e médias dos encerrados hoje")
    AoVivoResponse aoVivo(@RequestParam(required = false) Long setorId) {
        AoVivo v = indicadores.aoVivo(setorId);
        return new AoVivoResponse(
                v.calculadoEm(),
                v.emEspera(),
                v.emAndamento(),
                v.esperaMedia(),
                v.esperaMaxima(),
                TemposResponse.de(v.hoje()),
                ContagemResponse.de(v.esperaPorSetor()),
                ContagemResponse.de(v.andamentoPorSetor()),
                ContagemResponse.de(v.abertosPorEtiqueta()),
                Arrays.stream(v.abertosHojePorHora()).boxed().toList(),
                v.equipe().stream().map(IndicadoresController::atendente).toList(),
                v.maiorEspera().stream().map(IndicadoresController::naFila).toList(),
                indicadores.fuso().getId());
    }

    @GetMapping("/periodo")
    @Operation(
            operationId = "indicadoresPeriodo",
            summary = "Encerrados de 'de' a 'ate' (dias inclusive, fuso de negócio), por setor, etiqueta e atendente")
    PeriodoResponse periodo(
            @RequestParam LocalDate de, @RequestParam LocalDate ate, @RequestParam(required = false) Long setorId) {
        Periodo p = indicadores.periodo(de, ate, setorId);
        return new PeriodoResponse(
                p.de(),
                p.ate(),
                p.finalizados(),
                TemposResponse.de(p.tempos()),
                Arrays.stream(p.finalizadosPorHoraDeAbertura()).boxed().toList(),
                ContagemResponse.de(p.porSetor()),
                ContagemResponse.de(p.porEtiqueta()),
                p.desempenho().stream().map(IndicadoresController::desempenho).toList(),
                indicadores.fuso().getId());
    }

    private static AtendenteResponse atendente(Atendente a) {
        return new AtendenteResponse(a.id(), a.nome(), a.presenca(), a.emAndamento(), a.maisAntigoDesde());
    }

    private static NaFilaResponse naFila(NaFila n) {
        return new NaFilaResponse(n.atendimentoId(), n.contato(), n.setor(), n.esperaSegundos());
    }

    private static DesempenhoResponse desempenho(Desempenho d) {
        return new DesempenhoResponse(d.atendenteId(), d.nome(), d.finalizados(), TemposResponse.de(d.tempos()));
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> dataInvalida() {
        ProblemDetail problema =
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Use datas no formato AAAA-MM-DD.");
        problema.setProperty("codigo", "DADOS_INVALIDOS");
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problema);
    }
}

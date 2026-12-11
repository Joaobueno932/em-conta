package br.com.emconta.configuracoes.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.configuracoes.Abrangencia;
import br.com.emconta.configuracoes.nucleo.Feriados;
import br.com.emconta.configuracoes.nucleo.Feriados.Feriado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Tabela de feriados do calendário de dias úteis. Permissões na SecurityConfiguration do módulo de acesso. */
@RestController
@RequestMapping(path = "/api/v1/feriados", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Configurações", description = "Dados da empresa, parâmetros do sistema e auditoria")
class FeriadosController {

    @Schema(name = "Feriado")
    record FeriadoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) LocalDate data,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) Abrangencia abrangencia,
            @Schema(requiredMode = REQUIRED) String abrangenciaRotulo,
            @Schema(requiredMode = REQUIRED) Instant atualizadoEm,

            @Schema(description = "Vazio na carga inicial do sistema")
            ConfiguracoesApi.AutorResponse atualizadoPor,

            @Schema(requiredMode = REQUIRED) long versao) {}

    @Schema(name = "FeriadoRequest")
    record FeriadoRequest(
            @Schema(description = "Obrigatória na alteração (versão lida)")
            Long versao,

            @Schema(requiredMode = REQUIRED) @NotNull LocalDate data,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) @NotNull Abrangencia abrangencia,

            @Schema(requiredMode = REQUIRED, description = "10 a 500 caracteres")
            String justificativa) {}

    @Schema(name = "ExclusaoFeriadoRequest")
    record ExclusaoRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long versao,

            @Schema(requiredMode = REQUIRED, description = "10 a 500 caracteres")
            String justificativa) {}

    private final Feriados feriados;
    private final Autoria autoria;

    FeriadosController(Feriados feriados, Autoria autoria) {
        this.feriados = feriados;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(operationId = "listarFeriados", summary = "Feriados vigentes do ano (configuracoes:consultar)")
    List<FeriadoResponse> listar(@RequestParam @Min(2000) @Max(2100) int ano) {
        List<Feriado> lista = feriados.listar(ano);
        Map<Long, String> nomes = autoria.nomes(lista.stream()
                .map(Feriado::atualizadoPor)
                .filter(Objects::nonNull)
                .toList());
        return lista.stream().map(f -> resposta(f, nomes)).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "incluirFeriado", summary = "Inclui um feriado com justificativa (configuracoes:editar)")
    @ApiResponse(responseCode = "409", description = "FERIADO_JA_CADASTRADO")
    FeriadoResponse incluir(@Valid @RequestBody FeriadoRequest corpo) {
        long autor = autoria.usuarioAtual();
        return resposta(
                feriados.incluir(autor, corpo.data(), corpo.nome(), corpo.abrangencia(), corpo.justificativa()));
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "alterarFeriado", summary = "Altera data, nome ou abrangência (configuracoes:editar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE ou FERIADO_JA_CADASTRADO")
    FeriadoResponse alterar(@PathVariable long id, @Valid @RequestBody FeriadoRequest corpo) {
        return resposta(feriados.alterar(
                autoria.usuarioAtual(),
                id,
                corpo.versao(),
                corpo.data(),
                corpo.nome(),
                corpo.abrangencia(),
                corpo.justificativa()));
    }

    @PostMapping(path = "/{id}/exclusao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "excluirFeriado", summary = "Exclui o feriado com justificativa (configuracoes:editar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE")
    void excluir(@PathVariable long id, @Valid @RequestBody ExclusaoRequest corpo) {
        feriados.excluir(autoria.usuarioAtual(), id, corpo.versao(), corpo.justificativa());
    }

    private FeriadoResponse resposta(Feriado f) {
        return resposta(f, autoria.nomes(f.atualizadoPor() == null ? List.of() : List.of(f.atualizadoPor())));
    }

    private static FeriadoResponse resposta(Feriado f, Map<Long, String> nomes) {
        return new FeriadoResponse(
                f.id(),
                f.data(),
                f.nome(),
                f.abrangencia(),
                f.abrangencia().rotulo(),
                f.atualizadoEm(),
                f.atualizadoPor() == null
                        ? null
                        : new ConfiguracoesApi.AutorResponse(
                                f.atualizadoPor(), nomes.getOrDefault(f.atualizadoPor(), "Usuário removido")),
                f.versao());
    }
}

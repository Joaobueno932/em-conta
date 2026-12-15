package br.com.emconta.configuracoes.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.configuracoes.ConfiguracaoSimulador;
import br.com.emconta.configuracoes.ConfiguracoesSimulador;
import br.com.emconta.configuracoes.ConfiguracoesSimulador.Versao;
import br.com.emconta.configuracoes.nucleo.SimuladorConfiguracoes;
import br.com.emconta.configuracoes.web.ConfiguracoesApi.AutorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Configuração do simulador de economia, com versões e auditoria. Permissões na SecurityConfiguration. */
@RestController
@RequestMapping(path = "/api/v1/configuracoes/simulador", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Configurações", description = "Dados da empresa, parâmetros do sistema e auditoria")
class SimuladorConfiguracaoController {

    @Schema(name = "VersaoConfiguracaoSimulador", description = "Uma versão da configuração do simulador")
    record VersaoResponse(
            @Schema(requiredMode = REQUIRED) int versao,

            @Schema(requiredMode = REQUIRED, description = "Início da vigência")
            LocalDate vigenteDesde,

            @Schema(requiredMode = REQUIRED) ConfiguracaoSimulador configuracao,
            @Schema(requiredMode = REQUIRED) Instant criadaEm,

            @Schema(description = "Vazio na versão inicial (sistema)")
            AutorResponse criadaPor,

            @Schema(requiredMode = REQUIRED) String justificativa,

            @Schema(requiredMode = REQUIRED, description = "Verdadeiro na versão vigente hoje (a do simulador)")
            boolean vigente) {}

    @Schema(name = "ResumoVersaoConfiguracaoSimulador", description = "Versão no histórico, sem o conteúdo")
    record ResumoVersaoResponse(
            @Schema(requiredMode = REQUIRED) int versao,
            @Schema(requiredMode = REQUIRED) LocalDate vigenteDesde,
            @Schema(requiredMode = REQUIRED) Instant criadaEm,
            AutorResponse criadaPor,
            @Schema(requiredMode = REQUIRED) String justificativa,
            @Schema(requiredMode = REQUIRED) boolean vigente) {}

    @Schema(name = "AlteracaoConfiguracaoSimuladorRequest")
    record AlteracaoRequest(
            @Schema(requiredMode = REQUIRED, description = "Versão mais recente lida; outra pessoa gravou antes = 409")
            @NotNull
            Integer versao,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "Início da vigência: o simulador usa a versão a partir desta data e a cobrança,"
                            + " nas competências cujo último dia já está nela")
            @NotNull
            LocalDate vigenteDesde,

            @Schema(requiredMode = REQUIRED) @NotNull ConfiguracaoSimulador configuracao,
            @Schema(requiredMode = REQUIRED) String justificativa) {}

    private final ConfiguracoesSimulador leitura;
    private final SimuladorConfiguracoes edicao;
    private final Autoria autoria;

    SimuladorConfiguracaoController(ConfiguracoesSimulador leitura, SimuladorConfiguracoes edicao, Autoria autoria) {
        this.leitura = leitura;
        this.edicao = edicao;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(
            operationId = "obterConfiguracaoSimulador",
            summary = "Configuração vigente hoje (simulador:usar ou simulador:configurar)")
    VersaoResponse vigente() {
        Versao v = leitura.vigente();
        return resposta(v, v.numero());
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "alterarConfiguracaoSimulador",
            summary = "Grava uma versão nova com justificativa; cada campo alterado entra na auditoria"
                    + " (simulador:configurar). Sem mudança, devolve a vigente")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE")
    VersaoResponse alterar(@Valid @RequestBody AlteracaoRequest corpo) {
        Versao v = edicao.alterar(
                autoria.usuarioAtual(),
                corpo.versao(),
                corpo.vigenteDesde(),
                corpo.configuracao(),
                corpo.justificativa());
        return resposta(v, leitura.vigente().numero());
    }

    @GetMapping("/versoes")
    @Operation(
            operationId = "listarVersoesConfiguracaoSimulador",
            summary = "Versões da configuração, da mais recente à mais antiga (simulador:configurar)")
    List<ResumoVersaoResponse> versoes() {
        List<Versao> lista = leitura.versoes();
        int vigente = leitura.vigente().numero();
        Map<Long, String> nomes = autoria.nomes(
                lista.stream().map(Versao::criadaPor).filter(Objects::nonNull).toList());
        return lista.stream()
                .map(v -> new ResumoVersaoResponse(
                        v.numero(),
                        v.vigenteDesde(),
                        v.criadaEm(),
                        autor(v.criadaPor(), nomes),
                        v.justificativa(),
                        v.numero() == vigente))
                .toList();
    }

    @GetMapping("/versoes/{versao}")
    @Operation(
            operationId = "obterVersaoConfiguracaoSimulador",
            summary = "Uma versão da configuração, com o conteúdo (simulador:configurar)")
    @ApiResponse(responseCode = "404", description = "Versão inexistente")
    VersaoResponse versao(@PathVariable int versao) {
        Versao v = edicao.versao(versao);
        return resposta(v, leitura.vigente().numero());
    }

    private VersaoResponse resposta(Versao v, int vigente) {
        Map<Long, String> nomes = autoria.nomes(v.criadaPor() == null ? List.of() : List.of(v.criadaPor()));
        return new VersaoResponse(
                v.numero(),
                v.vigenteDesde(),
                v.configuracao(),
                v.criadaEm(),
                autor(v.criadaPor(), nomes),
                v.justificativa(),
                v.numero() == vigente);
    }

    private static AutorResponse autor(Long id, Map<Long, String> nomes) {
        return id == null ? null : new AutorResponse(id, nomes.getOrDefault(id, "Usuário removido"));
    }
}

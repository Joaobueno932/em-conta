package br.com.emconta.associados.web;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.cadastro.AcaoHistorico;
import br.com.emconta.associados.cadastro.AcaoHistorico.CategoriaHistorico;
import br.com.emconta.associados.cadastro.FalhaCadastro;
import br.com.emconta.associados.cadastro.HistoricoGeral;
import br.com.emconta.associados.cadastro.HistoricoGeral.Item;
import br.com.emconta.associados.cadastro.HistoricoGeral.Ordem;
import br.com.emconta.associados.web.AssociadosApi.AlteracaoResponse;
import br.com.emconta.associados.web.AssociadosApi.AssociadoReferenciaResponse;
import br.com.emconta.associados.web.AssociadosApi.AutorResponse;
import br.com.emconta.associados.web.AssociadosApi.PaginaHistoricoGeralResponse;
import br.com.emconta.associados.web.AssociadosApi.RegistroHistoricoGeralResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Histórico de alterações entre associados (HA-01 a HA-08, DT-01 a DT-11). As permissões de cada rota são
 * exigidas na SecurityConfiguration do módulo de acesso.
 */
@RestController
@RequestMapping(path = "/api/v1/historico", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Associados", description = "Associados PF/PJ, contatos e unidades consumidoras")
class HistoricoGeralController {

    private final HistoricoGeral historico;
    private final Autoria autoria;

    HistoricoGeralController(HistoricoGeral historico, Autoria autoria) {
        this.historico = historico;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(
            operationId = "consultarHistoricoGeral",
            summary = "Alterações de todos os associados, com busca, filtros e período em instantes UTC"
                    + " (associados:consultar-historico)")
    PaginaHistoricoGeralResponse consultar(
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) CategoriaHistorico categoria,
            @RequestParam(required = false) @Size(max = 20) List<AcaoHistorico> acao,
            @RequestParam(required = false) Long associadoId,
            @RequestParam(required = false) Long autorId,
            @RequestParam(required = false) Instant desde,
            @RequestParam(required = false) Instant ate,
            @RequestParam(defaultValue = "RECENTES") Ordem ordem,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(HistoricoGeral.TAMANHO_MAXIMO_PAGINA) int tamanho) {
        Page<Item> itens = historico.consultar(new HistoricoGeral.Filtro(
                busca, categoria, acao, associadoId, autorId, desde, ate, ordem, pagina, tamanho));
        Set<Long> autores = new HashSet<>();
        itens.forEach(item -> autores.add(item.registro().autorId()));
        Map<Long, String> nomes = autoria.nomes(autores);
        return new PaginaHistoricoGeralResponse(
                itens.getContent().stream().map(item -> resposta(item, nomes)).toList(),
                itens.getNumber(),
                itens.getSize(),
                itens.getTotalElements(),
                itens.getTotalPages());
    }

    @GetMapping("/{registroId}")
    @Operation(
            operationId = "obterRegistroHistorico",
            summary = "Um registro do histórico, para o detalhe (associados:consultar-historico)")
    @ApiResponse(responseCode = "404", description = "REGISTRO_NAO_ENCONTRADO")
    RegistroHistoricoGeralResponse obter(@PathVariable long registroId) {
        Item item = historico
                .obter(registroId)
                .orElseThrow(() -> FalhaCadastro.naoEncontrado(
                        "REGISTRO_NAO_ENCONTRADO", "Registro do histórico não encontrado."));
        return resposta(item, autoria.nomes(List.of(item.registro().autorId())));
    }

    private static RegistroHistoricoGeralResponse resposta(Item item, Map<Long, String> nomes) {
        var r = item.registro();
        return new RegistroHistoricoGeralResponse(
                r.id(),
                "EVT-%06d".formatted(r.id()),
                r.ocorridoEm(),
                new AssociadoReferenciaResponse(item.associadoId(), item.associadoNome(), item.associadoTipo()),
                r.acao(),
                r.acao().categoria(),
                r.ucId(),
                r.contatoId(),
                r.referencia(),
                new AutorResponse(r.autorId(), nomes.getOrDefault(r.autorId(), "Usuário #" + r.autorId())),
                r.alteracoes().stream().map(AlteracaoResponse::de).toList());
    }
}

package br.com.emconta.faturamento.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.CatalogoAssociados;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Cobranca;
import br.com.emconta.faturamento.cobrancas.ConsultaCobrancas;
import br.com.emconta.faturamento.cobrancas.LinksPagamento;
import br.com.emconta.faturamento.cobrancas.LinksPagamento.Finalidade;
import br.com.emconta.faturamento.cobrancas.LinksPagamento.Link;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Links de pagamento Pix e renegociação de débitos vencidos. Cartão: fora do escopo atual. */
@RestController
@Tag(name = "Links de pagamento", description = "Links Pix (renegociação e avulso) na Solução 360")
class LinksController {

    private final LinksPagamento links;
    private final ConsultaCobrancas consulta;
    private final CatalogoAssociados associados;
    private final Autoria autoria;

    LinksController(LinksPagamento links, ConsultaCobrancas consulta, CatalogoAssociados associados, Autoria autoria) {
        this.links = links;
        this.consulta = consulta;
        this.associados = associados;
        this.autoria = autoria;
    }

    @Schema(name = "LinkPagamento")
    record LinkResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "LNK-0001")
            String codigo,

            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String associadoNome,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"RENEGOCIACAO", "AVULSA"})
            String finalidade,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"PIX"})
            String meio,

            @Schema(requiredMode = REQUIRED) BigDecimal valor,
            @Schema(requiredMode = REQUIRED) String descricao,
            @Schema(requiredMode = REQUIRED) LocalDate validoAte,
            String pixCopiaCola,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ATIVO", "EXPIRADO", "FALHA"})
            String situacao,

            @Schema(requiredMode = REQUIRED) boolean pago,
            String falhaMotivo,

            @Schema(description = "Códigos das cobranças renegociadas")
            String cobrancasOrigem,

            String idExterno,
            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) String criadoPor) {}

    @Schema(name = "NovoLinkRequest")
    record NovoLinkRequest(
            @Schema(requiredMode = REQUIRED) @NotNull Long associadoId,
            @Schema(requiredMode = REQUIRED) @NotNull Finalidade finalidade,
            @Schema(requiredMode = REQUIRED) @NotNull BigDecimal valor,

            @Schema(requiredMode = REQUIRED) @Size(max = 300)
            String descricao,

            @Schema(requiredMode = REQUIRED) @NotNull LocalDate validoAte,

            @Schema(description = "Cobranças vencidas renegociadas (finalidade RENEGOCIACAO)") @Size(max = 100)
            List<Long> cobrancaIds) {}

    @Schema(name = "AssociadoComDebitos")
    record DevedorResponse(
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) long cobrancas,
            @Schema(requiredMode = REQUIRED) BigDecimal total) {}

    @Schema(name = "DebitoVencido")
    record DebitoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String codigo,
            @Schema(requiredMode = REQUIRED) String competencia,
            @Schema(requiredMode = REQUIRED) LocalDate vencimento,
            @Schema(requiredMode = REQUIRED) BigDecimal valor) {}

    @GetMapping(path = "/api/v1/links", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listarLinks", summary = "Links de pagamento (cobrancas:consultar)")
    List<LinkResponse> listar(
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(required = false) @Size(max = 20) String situacao,
            @RequestParam(required = false) Finalidade finalidade) {
        return respostas(links.listar(busca, situacao, finalidade));
    }

    @GetMapping(path = "/api/v1/links/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "obterLink",
            summary = "Detalhe do link, com a situação do Pix consultada na Solução 360 (cobrancas:consultar)")
    LinkResponse obter(@PathVariable long id) {
        return respostas(List.of(links.consultar(id))).getFirst();
    }

    @PostMapping(
            path = "/api/v1/links",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "criarLink", summary = "Cria link Pix na Solução 360 (cobrancas:emitir)")
    ResponseEntity<LinkResponse> criar(@Valid @RequestBody NovoLinkRequest corpo) {
        long id = links.criar(
                autoria.usuarioAtual(),
                corpo.associadoId(),
                corpo.finalidade(),
                corpo.valor(),
                corpo.descricao(),
                corpo.validoAte(),
                corpo.cobrancaIds());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(respostas(List.of(links.obter(id).orElseThrow())).getFirst());
    }

    @GetMapping(path = "/api/v1/renegociacoes/associados", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "associadosComDebitos",
            summary = "Associados com cobranças vencidas (cobrancas:consultar)")
    List<DevedorResponse> devedores(@RequestParam(required = false) @Size(max = 100) String busca) {
        return consulta.devedores(busca).stream()
                .map(d -> new DevedorResponse(d.associadoId(), d.nome(), d.cobrancas(), d.total()))
                .toList();
    }

    @GetMapping(path = "/api/v1/renegociacoes/associados/{id}/debitos", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "debitosVencidos", summary = "Cobranças vencidas do associado (cobrancas:consultar)")
    List<DebitoResponse> debitos(@PathVariable long id) {
        return consulta.vencidas(id).stream()
                .map((Cobranca c) ->
                        new DebitoResponse(c.id(), c.codigo(), c.competencia().toString(), c.vencimento(), c.valor()))
                .toList();
    }

    private List<LinkResponse> respostas(List<Link> lista) {
        Map<Long, String> nomes = new HashMap<>();
        associados
                .porIds(lista.stream().map(Link::associadoId).distinct().toList())
                .forEach(a -> nomes.put(a.id(), a.nome()));
        Map<Long, String> autores =
                autoria.nomes(lista.stream().map(Link::criadoPor).distinct().toList());
        return lista.stream()
                .map(l -> new LinkResponse(
                        l.id(),
                        l.codigo(),
                        l.associadoId(),
                        nomes.getOrDefault(l.associadoId(), "—"),
                        l.finalidade().name(),
                        "PIX",
                        l.valor(),
                        l.descricao(),
                        l.validoAte(),
                        l.pixCopiaCola(),
                        l.situacao(),
                        l.pago(),
                        l.falhaMotivo(),
                        l.cobrancasOrigem(),
                        l.guid(),
                        l.criadoEm(),
                        autores.getOrDefault(l.criadoPor(), "Usuário #" + l.criadoPor())))
                .toList();
    }
}

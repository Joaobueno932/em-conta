package br.com.emconta.usinas.web;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.usinas.cadastro.CadastroInstituicoes;
import br.com.emconta.usinas.cadastro.ConsultaUsinas;
import br.com.emconta.usinas.cadastro.ConsultaUsinas.SituacaoInstituicao;
import br.com.emconta.usinas.cadastro.HistoricoUsinas;
import br.com.emconta.usinas.cadastro.Instituicao;
import br.com.emconta.usinas.web.UsinasApi.EdicaoInstituicaoRequest;
import br.com.emconta.usinas.web.UsinasApi.InstituicaoRequest;
import br.com.emconta.usinas.web.UsinasApi.InstituicaoResponse;
import br.com.emconta.usinas.web.UsinasApi.InstituicaoResumoResponse;
import br.com.emconta.usinas.web.UsinasApi.OpcaoInstituicaoResponse;
import br.com.emconta.usinas.web.UsinasApi.PaginaHistoricoResponse;
import br.com.emconta.usinas.web.UsinasApi.PaginaInstituicoesResponse;
import br.com.emconta.usinas.web.UsinasApi.SituacaoInstituicaoRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Instituições (o investidor dono das fazendas; as usinas herdam a da fazenda). As permissões de cada rota são
 * exigidas na SecurityConfiguration do módulo de acesso.
 */
@RestController
@RequestMapping(path = "/api/v1/instituicoes", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Usinas", description = "Fazendas, usinas e vínculos cadastrais com UCs")
class InstituicoesController {

    private final CadastroInstituicoes cadastro;
    private final ConsultaUsinas consulta;
    private final HistoricoUsinas historico;
    private final Autoria autoria;

    InstituicoesController(
            CadastroInstituicoes cadastro, ConsultaUsinas consulta, HistoricoUsinas historico, Autoria autoria) {
        this.cadastro = cadastro;
        this.consulta = consulta;
        this.historico = historico;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(
            operationId = "listarInstituicoes",
            summary = "Lista paginada; busca por nome ou código INS; ativas por padrão (instituicoes:consultar)")
    PaginaInstituicoesResponse listar(
            @RequestParam(required = false) @Size(max = 100) String busca,
            @RequestParam(defaultValue = "ATIVAS") SituacaoInstituicao situacao,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(ConsultaUsinas.TAMANHO_MAXIMO_PAGINA) int tamanho) {
        Page<ConsultaUsinas.ResumoInstituicao> page = consulta.instituicoes(busca, situacao, pagina, tamanho);
        return new PaginaInstituicoesResponse(
                page.getContent().stream()
                        .map(i -> new InstituicaoResumoResponse(
                                i.id(), Instituicao.codigo(i.id()), i.nome(), i.ativa(), i.fazendas(), i.usinas()))
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    @GetMapping("/opcoes")
    @Operation(
            operationId = "opcoesInstituicoes",
            summary = "Id, nome e situação das instituições, para escolher (só ativas) ou filtrar (inclusive inativas)"
                    + " (usinas:consultar, usinas:cadastrar, usinas:editar ou instituicoes:consultar)")
    List<OpcaoInstituicaoResponse> opcoes(@RequestParam(defaultValue = "false") boolean incluirInativas) {
        return consulta.opcoesInstituicoes(incluirInativas).stream()
                .map(i -> new OpcaoInstituicaoResponse(i.id(), i.nome(), i.ativa()))
                .toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "cadastrarInstituicao", summary = "Cadastra instituição (instituicoes:cadastrar)")
    @ApiResponse(responseCode = "201", description = "Instituição cadastrada")
    @ApiResponse(responseCode = "409", description = "INSTITUICAO_JA_CADASTRADA")
    ResponseEntity<InstituicaoResponse> cadastrar(@Valid @RequestBody InstituicaoRequest corpo) {
        Instituicao instituicao = cadastro.cadastrar(autoria.usuarioAtual(), corpo.nome());
        return ResponseEntity.status(HttpStatus.CREATED).body(resposta(instituicao));
    }

    @GetMapping("/{id}")
    @Operation(operationId = "obterInstituicao", summary = "Dados da instituição (instituicoes:consultar)")
    InstituicaoResponse obter(@PathVariable long id) {
        return resposta(cadastro.instituicao(id));
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "editarInstituicao", summary = "Renomeia a instituição (instituicoes:editar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE ou INSTITUICAO_JA_CADASTRADA")
    InstituicaoResponse editar(@PathVariable long id, @Valid @RequestBody EdicaoInstituicaoRequest corpo) {
        return resposta(cadastro.alterar(autoria.usuarioAtual(), id, corpo.versao(), corpo.nome()));
    }

    @PostMapping(path = "/{id}/inativacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "inativarInstituicao",
            summary = "Inativa a instituição sem fazenda nem usina ligada (instituicoes:alterar-situacao)")
    @ApiResponse(
            responseCode = "409",
            description = "CONFLITO_CONCORRENTE ou INSTITUICAO_EM_USO (com fazendas e usinasSemFazenda)")
    InstituicaoResponse inativar(@PathVariable long id, @Valid @RequestBody SituacaoInstituicaoRequest corpo) {
        return resposta(cadastro.inativar(autoria.usuarioAtual(), id, corpo.versao()));
    }

    @PostMapping(path = "/{id}/reativacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "reativarInstituicao", summary = "Reativa a instituição (instituicoes:alterar-situacao)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE")
    InstituicaoResponse reativar(@PathVariable long id, @Valid @RequestBody SituacaoInstituicaoRequest corpo) {
        return resposta(cadastro.reativar(autoria.usuarioAtual(), id, corpo.versao()));
    }

    @GetMapping("/{id}/historico")
    @Operation(
            operationId = "historicoInstituicao",
            summary = "Cadastro, edição e situação da instituição (usinas:consultar-historico)")
    PaginaHistoricoResponse historico(
            @PathVariable long id,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int tamanho) {
        cadastro.instituicao(id);
        return UsinasController.paginaHistorico(historico.daInstituicao(id, pagina, tamanho), autoria);
    }

    private InstituicaoResponse resposta(Instituicao i) {
        Map<Long, String> nomes = autoria.nomes(List.of(i.getCriadoPor(), i.getAtualizadoPor()));
        return new InstituicaoResponse(
                i.getId(),
                i.codigo(),
                i.getNome(),
                i.isAtiva(),
                i.getCriadoEm(),
                UsinasController.autor(i.getCriadoPor(), nomes),
                i.getAtualizadoEm(),
                UsinasController.autor(i.getAtualizadoPor(), nomes),
                i.getVersao());
    }
}

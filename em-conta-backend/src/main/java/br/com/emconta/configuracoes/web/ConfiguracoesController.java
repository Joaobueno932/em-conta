package br.com.emconta.configuracoes.web;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.configuracoes.ParametroSistema;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Area;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Filtro;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Registro;
import br.com.emconta.configuracoes.nucleo.AuditoriaUnificada;
import br.com.emconta.configuracoes.nucleo.Empresas;
import br.com.emconta.configuracoes.nucleo.Parametros;
import br.com.emconta.configuracoes.nucleo.Parametros.Vigente;
import br.com.emconta.configuracoes.web.ConfiguracoesApi.AlteracaoParametroRequest;
import br.com.emconta.configuracoes.web.ConfiguracoesApi.AutorResponse;
import br.com.emconta.configuracoes.web.ConfiguracoesApi.EmpresaRequest;
import br.com.emconta.configuracoes.web.ConfiguracoesApi.EmpresaResponse;
import br.com.emconta.configuracoes.web.ConfiguracoesApi.PaginaAuditoriaResponse;
import br.com.emconta.configuracoes.web.ConfiguracoesApi.ParametroResponse;
import br.com.emconta.configuracoes.web.ConfiguracoesApi.RegistroAuditoriaResponse;
import br.com.emconta.plataforma.auditoria.FonteAuditoria;
import br.com.emconta.plataforma.auditoria.FonteAuditoria.Tipo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Empresa, parâmetros do sistema e auditoria. Permissões na SecurityConfiguration do módulo de acesso. */
@RestController
@RequestMapping(path = "/api/v1", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Configurações", description = "Dados da empresa, parâmetros do sistema e auditoria")
class ConfiguracoesController {

    private final Empresas empresas;
    private final Parametros parametros;
    private final AuditoriaConfiguracao auditoria;
    private final AuditoriaUnificada unificada;
    private final Autoria autoria;

    ConfiguracoesController(
            Empresas empresas,
            Parametros parametros,
            AuditoriaConfiguracao auditoria,
            AuditoriaUnificada unificada,
            Autoria autoria) {
        this.empresas = empresas;
        this.parametros = parametros;
        this.auditoria = auditoria;
        this.unificada = unificada;
        this.autoria = autoria;
    }

    @GetMapping("/empresa")
    @Operation(operationId = "obterEmpresa", summary = "Dados da empresa (configuracoes:consultar)")
    EmpresaResponse empresa() {
        return resposta(empresas.obter());
    }

    @PutMapping(path = "/empresa", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "editarEmpresa",
            summary = "Substitui os dados da empresa; cada campo alterado entra na auditoria (configuracoes:editar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE")
    EmpresaResponse editarEmpresa(@Valid @RequestBody EmpresaRequest corpo) {
        return resposta(empresas.alterar(
                autoria.usuarioAtual(),
                corpo.versao(),
                new Empresas.Dados(
                        corpo.razaoSocial(),
                        corpo.nomeFantasia(),
                        corpo.cnpj(),
                        corpo.email(),
                        corpo.telefone(),
                        corpo.endereco(),
                        corpo.cidade(),
                        corpo.uf(),
                        corpo.cep()),
                corpo.justificativa()));
    }

    @GetMapping("/parametros")
    @Operation(
            operationId = "listarParametros",
            summary = "Parâmetros do sistema com o valor vigente; sem valor = pendente (configuracoes:consultar)")
    List<ParametroResponse> parametros() {
        List<Vigente> lista = parametros.listar();
        Map<Long, String> nomes = autoria.nomes(lista.stream()
                .map(Vigente::atualizadoPor)
                .filter(Objects::nonNull)
                .toList());
        return lista.stream().map(v -> resposta(v, nomes)).toList();
    }

    @PutMapping(path = "/parametros/{chave}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "alterarParametro",
            summary = "Altera o valor com justificativa obrigatória; antes e depois vão à auditoria"
                    + " (configuracoes:editar)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE")
    ParametroResponse alterarParametro(
            @PathVariable ParametroSistema chave, @Valid @RequestBody AlteracaoParametroRequest corpo) {
        Vigente vigente =
                parametros.alterar(autoria.usuarioAtual(), chave, corpo.versao(), corpo.valor(), corpo.justificativa());
        return resposta(
                vigente, autoria.nomes(vigente.atualizadoPor() == null ? List.of() : List.of(vigente.atualizadoPor())));
    }

    @GetMapping("/parametros/{chave}/historico")
    @Operation(
            operationId = "historicoParametro",
            summary = "Alterações do parâmetro, da mais recente à mais antiga (configuracoes:consultar)")
    PaginaAuditoriaResponse historicoParametro(
            @PathVariable ParametroSistema chave,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int tamanho) {
        return pagina(auditoria.listar(new Filtro(Area.PARAMETROS, chave.name(), null, null, null), pagina, tamanho));
    }

    @GetMapping("/auditoria")
    @Operation(
            operationId = "listarAuditoria",
            summary = "Auditoria unificada, somente leitura: segurança, configurações e cadastro; filtros por tipo,"
                    + " área (EMPRESA e PARAMETROS implicam CONFIGURACOES), autor e período [desde, ate)"
                    + " (auditoria:consultar). Navega até os 5.000 registros mais recentes do filtro")
    PaginaAuditoriaResponse auditoria(
            @RequestParam(required = false) Tipo tipo,
            @RequestParam(required = false) String area,
            @RequestParam(required = false) Long autorId,
            @RequestParam(required = false) Instant desde,
            @RequestParam(required = false) Instant ate,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanho) {
        Tipo efetivo = tipo == null
                        && ("EMPRESA".equals(area)
                                || "PARAMETROS".equals(area)
                                || "FERIADOS".equals(area)
                                || "SIMULADOR".equals(area))
                ? Tipo.CONFIGURACOES
                : tipo;
        Page<FonteAuditoria.Registro> page =
                unificada.listar(efetivo, new FonteAuditoria.Filtro(area, autorId, desde, ate), pagina, tamanho);
        Set<Long> autores = new HashSet<>();
        page.getContent().forEach(r -> {
            if (r.autorId() != null) {
                autores.add(r.autorId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(autores);
        return new PaginaAuditoriaResponse(
                page.getContent().stream()
                        .map(r -> new RegistroAuditoriaResponse(
                                r.tipo().name(),
                                r.id(),
                                r.ocorridoEm(),
                                autor(r.autorId(), nomes),
                                r.area(),
                                r.acao(),
                                r.referencia(),
                                r.referenciaRotulo(),
                                r.campo(),
                                r.antes(),
                                r.depois(),
                                r.justificativa(),
                                r.detalhes()))
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    private PaginaAuditoriaResponse pagina(Page<Registro> page) {
        Set<Long> autores = new HashSet<>();
        page.getContent().forEach(r -> {
            if (r.autorId() != null) {
                autores.add(r.autorId());
            }
        });
        Map<Long, String> nomes = autoria.nomes(autores);
        return new PaginaAuditoriaResponse(
                page.getContent().stream()
                        .map(r -> new RegistroAuditoriaResponse(
                                Tipo.CONFIGURACOES.name(),
                                r.id(),
                                r.ocorridoEm(),
                                autor(r.autorId(), nomes),
                                r.area().name(),
                                r.acao().name(),
                                r.referencia(),
                                AuditoriaConfiguracao.rotulo(r),
                                r.campo(),
                                r.antes(),
                                r.depois(),
                                r.justificativa(),
                                null))
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    private EmpresaResponse resposta(Empresas.Empresa e) {
        Map<Long, String> nomes = autoria.nomes(e.atualizadoPor() == null ? List.of() : List.of(e.atualizadoPor()));
        Empresas.Dados d = e.dados();
        return new EmpresaResponse(
                d.razaoSocial(),
                d.nomeFantasia(),
                d.cnpj(),
                d.email(),
                d.telefone(),
                d.endereco(),
                d.cidade(),
                d.uf(),
                d.cep(),
                e.atualizadoEm(),
                autor(e.atualizadoPor(), nomes),
                e.versao());
    }

    private static ParametroResponse resposta(Vigente v, Map<Long, String> nomes) {
        ParametroSistema p = v.parametro();
        return new ParametroResponse(
                p.name(),
                p.titulo(),
                p.descricao(),
                p.unidade().name(),
                v.valor(),
                p.minimo(),
                p.maximo(),
                p.origem(),
                p.alcance(),
                v.atualizadoEm(),
                autor(v.atualizadoPor(), nomes),
                v.versao());
    }

    private static AutorResponse autor(Long id, Map<Long, String> nomes) {
        return id == null ? null : new AutorResponse(id, nomes.getOrDefault(id, "Usuário removido"));
    }
}

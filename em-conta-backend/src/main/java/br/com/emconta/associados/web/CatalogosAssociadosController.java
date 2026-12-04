package br.com.emconta.associados.web;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.cadastro.CamposPersonalizados;
import br.com.emconta.associados.cadastro.TagsAssociado;
import br.com.emconta.associados.web.AssociadosApi.CampoPersonalizadoRequest;
import br.com.emconta.associados.web.AssociadosApi.CampoPersonalizadoResponse;
import br.com.emconta.associados.web.AssociadosApi.EdicaoCampoPersonalizadoRequest;
import br.com.emconta.associados.web.AssociadosApi.NovaTagRequest;
import br.com.emconta.associados.web.AssociadosApi.TagResponse;
import br.com.emconta.associados.web.AssociadosApi.VersaoRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Catálogos compartilhados do cadastro de associados: tags e campos personalizados. As permissões de cada
 * rota são exigidas na SecurityConfiguration do módulo de acesso.
 */
@RestController
@RequestMapping(path = "/api/v1/associados", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Associados", description = "Associados PF/PJ, contatos e unidades consumidoras")
class CatalogosAssociadosController {

    private final TagsAssociado tags;
    private final CamposPersonalizados campos;
    private final Autoria autoria;

    CatalogosAssociadosController(TagsAssociado tags, CamposPersonalizados campos, Autoria autoria) {
        this.tags = tags;
        this.campos = campos;
        this.autoria = autoria;
    }

    @GetMapping("/tags")
    @Operation(operationId = "listarTagsAssociado", summary = "Catálogo de tags, por nome (associados:consultar)")
    List<TagResponse> tags() {
        return tags.listar().stream().map(TagResponse::de).toList();
    }

    @PostMapping(path = "/tags", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "criarTagAssociado",
            summary = "Cria tag no catálogo, a partir do formulário (associados:cadastrar ou associados:editar)")
    @ApiResponse(responseCode = "201", description = "Tag criada")
    @ApiResponse(responseCode = "409", description = "TAG_JA_CADASTRADA: mesmo nome, sem diferenciar caixa e acentos")
    ResponseEntity<TagResponse> criarTag(@Valid @RequestBody NovaTagRequest corpo) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(TagResponse.de(tags.criar(autoria.usuarioAtual(), corpo.nome())));
    }

    @GetMapping("/campos-personalizados")
    @Operation(
            operationId = "listarCamposPersonalizados",
            summary = "Campos personalizados ativos e inativos, na ordem do catálogo (associados:consultar)")
    List<CampoPersonalizadoResponse> campos() {
        return campos.listar().stream().map(CampoPersonalizadoResponse::de).toList();
    }

    @PostMapping(path = "/campos-personalizados", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "criarCampoPersonalizado", summary = "Cria campo ativo (associados:configurar-campos)")
    @ApiResponse(responseCode = "201", description = "Campo criado")
    @ApiResponse(responseCode = "409", description = "CAMPO_JA_CADASTRADO: mesmo nome entre os não excluídos")
    ResponseEntity<CampoPersonalizadoResponse> criarCampo(@Valid @RequestBody CampoPersonalizadoRequest corpo) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CampoPersonalizadoResponse.de(campos.criar(autoria.usuarioAtual(), corpo.dados())));
    }

    @PutMapping(path = "/campos-personalizados/{campoId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "editarCampoPersonalizado",
            summary = "Edita nome, descrição, obrigatoriedade e, sem valores gravados, o tipo"
                    + " (associados:configurar-campos)")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE, CAMPO_JA_CADASTRADO ou CAMPO_COM_VALORES")
    CampoPersonalizadoResponse editarCampo(
            @PathVariable long campoId, @Valid @RequestBody EdicaoCampoPersonalizadoRequest corpo) {
        return CampoPersonalizadoResponse.de(
                campos.alterar(autoria.usuarioAtual(), campoId, corpo.versao(), corpo.dados()));
    }

    @PostMapping(path = "/campos-personalizados/{campoId}/ativacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "ativarCampoPersonalizado", summary = "Volta ao formulário (associados:configurar-campos)")
    CampoPersonalizadoResponse ativarCampo(@PathVariable long campoId, @Valid @RequestBody VersaoRequest corpo) {
        return CampoPersonalizadoResponse.de(
                campos.alterarSituacao(autoria.usuarioAtual(), campoId, corpo.versao(), true));
    }

    @PostMapping(path = "/campos-personalizados/{campoId}/desativacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "desativarCampoPersonalizado",
            summary = "Sai do formulário; os valores gravados ficam (associados:configurar-campos)")
    CampoPersonalizadoResponse desativarCampo(@PathVariable long campoId, @Valid @RequestBody VersaoRequest corpo) {
        return CampoPersonalizadoResponse.de(
                campos.alterarSituacao(autoria.usuarioAtual(), campoId, corpo.versao(), false));
    }

    @PostMapping(path = "/campos-personalizados/{campoId}/exclusao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "excluirCampoPersonalizado",
            summary = "Exclusão lógica: sai do catálogo e da ficha; os valores ficam no banco"
                    + " (associados:configurar-campos)")
    @ApiResponse(responseCode = "204", description = "Campo excluído")
    ResponseEntity<Void> excluirCampo(@PathVariable long campoId, @Valid @RequestBody VersaoRequest corpo) {
        campos.excluir(autoria.usuarioAtual(), campoId, corpo.versao());
        return ResponseEntity.noContent().build();
    }
}

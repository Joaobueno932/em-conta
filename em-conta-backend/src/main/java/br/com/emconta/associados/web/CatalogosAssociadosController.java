package br.com.emconta.associados.web;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.cadastro.TagsAssociado;
import br.com.emconta.associados.web.AssociadosApi.NovaTagRequest;
import br.com.emconta.associados.web.AssociadosApi.TagResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Catálogos compartilhados do cadastro de associados (tags). As permissões de cada rota são exigidas na
 * SecurityConfiguration do módulo de acesso.
 */
@RestController
@RequestMapping(path = "/api/v1/associados", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Associados", description = "Associados PF/PJ, contatos e unidades consumidoras")
class CatalogosAssociadosController {

    private final TagsAssociado tags;
    private final Autoria autoria;

    CatalogosAssociadosController(TagsAssociado tags, Autoria autoria) {
        this.tags = tags;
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
}

package br.com.emconta.associados.web;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.cadastro.NotasAssociado;
import br.com.emconta.associados.cadastro.NotasAssociado.Nota;
import br.com.emconta.associados.web.AssociadosApi.NotaResponse;
import br.com.emconta.associados.web.AssociadosApi.NovaNotaRequest;
import br.com.emconta.associados.web.AssociadosApi.PaginaNotasResponse;
import br.com.emconta.associados.web.AssociadosApi.UsuarioReferenciaResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Notas da linha do tempo do associado (AD-05, AD-10). As permissões de cada rota são exigidas na
 * SecurityConfiguration do módulo de acesso.
 */
@RestController
@RequestMapping(path = "/api/v1/associados/{id}/notas", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Associados", description = "Associados PF/PJ, contatos e unidades consumidoras")
class NotasAssociadoController {

    private final NotasAssociado notas;
    private final Autoria autoria;

    NotasAssociadoController(NotasAssociado notas, Autoria autoria) {
        this.notas = notas;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(
            operationId = "listarNotasAssociado",
            summary = "Notas do associado, da mais recente para a mais antiga (associados:consultar-historico)")
    PaginaNotasResponse listar(
            @PathVariable long id,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int tamanho) {
        Page<Nota> pag = notas.listar(id, pagina, tamanho);
        Map<Long, String> nomes = autoria.nomes(NotasAssociado.usuarios(pag.getContent()));
        return new PaginaNotasResponse(
                pag.getContent().stream().map(nota -> resposta(nota, nomes)).toList(),
                pag.getNumber(),
                pag.getSize(),
                pag.getTotalElements(),
                pag.getTotalPages());
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "registrarNotaAssociado", summary = "Registra nota com menções (associados:anotar)")
    @ApiResponse(responseCode = "201", description = "Nota registrada")
    ResponseEntity<NotaResponse> registrar(@PathVariable long id, @Valid @RequestBody NovaNotaRequest corpo) {
        Nota nota = notas.registrar(autoria.usuarioAtual(), id, corpo.texto(), corpo.mencoes());
        Map<Long, String> nomes = autoria.nomes(NotasAssociado.usuarios(List.of(nota)));
        return ResponseEntity.status(HttpStatus.CREATED).body(resposta(nota, nomes));
    }

    private static NotaResponse resposta(Nota nota, Map<Long, String> nomes) {
        return new NotaResponse(
                nota.id(),
                nota.texto(),
                usuario(nota.autorId(), nomes),
                nota.criadoEm(),
                nota.mencoes().stream().map(id -> usuario(id, nomes)).toList());
    }

    private static UsuarioReferenciaResponse usuario(long id, Map<Long, String> nomes) {
        return new UsuarioReferenciaResponse(id, nomes.getOrDefault(id, "Usuário #" + id));
    }
}

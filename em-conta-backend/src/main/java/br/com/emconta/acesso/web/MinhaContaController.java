package br.com.emconta.acesso.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.acesso.usuarios.MinhaConta;
import br.com.emconta.acesso.usuarios.MinhaConta.Conta;
import br.com.emconta.acesso.usuarios.MinhaConta.Foto;
import br.com.emconta.acesso.usuarios.MinhaConta.Tema;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.time.Instant;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Minha conta: o usuário da sessão mantém o próprio telefone, a foto e o tema. Qualquer sessão válida. */
@RestController
@RequestMapping(path = "/api/v1/usuarios/eu", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Usuários", description = "Usuários, convites e perfis")
class MinhaContaController {

    @Schema(name = "MinhaConta", description = "Dados que o próprio usuário mantém")
    record ContaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String email,
            @Schema(description = "Só dígitos, com DDD") String telefone,
            @Schema(requiredMode = REQUIRED) boolean temFoto,
            Instant fotoAtualizadaEm) {

        static ContaResponse de(Conta c) {
            return new ContaResponse(c.id(), c.nome(), c.email(), c.telefone(), c.temFoto(), c.fotoAtualizadaEm());
        }
    }

    @Schema(name = "EdicaoMinhaContaRequest", description = "Telefone com DDD; vazio ou nulo remove")
    record EdicaoContaRequest(String telefone) {}

    @Schema(name = "PreferenciasUsuario", description = "Tema ausente: ainda não escolhido (vale o do navegador)")
    record PreferenciasResponse(Tema tema) {}

    @Schema(name = "PreferenciasUsuarioRequest")
    record PreferenciasRequest(
            @Schema(requiredMode = REQUIRED) Tema tema) {}

    private final MinhaConta minhaConta;
    private final Autoria autoria;

    MinhaContaController(MinhaConta minhaConta, Autoria autoria) {
        this.minhaConta = minhaConta;
        this.autoria = autoria;
    }

    @GetMapping
    @Operation(operationId = "obterMinhaConta", summary = "Dados da própria conta (sessão válida)")
    ContaResponse conta() {
        return ContaResponse.de(minhaConta.conta(autoria.usuarioAtual()));
    }

    @PatchMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "editarMinhaConta", summary = "Altera o próprio telefone (sessão válida)")
    ContaResponse editar(@RequestBody EdicaoContaRequest corpo) {
        return ContaResponse.de(minhaConta.alterarTelefone(autoria.usuarioAtual(), corpo.telefone()));
    }

    @PutMapping(path = "/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            operationId = "enviarMinhaFoto",
            summary = "Envia a própria foto (JPG ou PNG, até 2 MB), guardada no armazenamento de objetos")
    @ApiResponse(responseCode = "413", description = "FOTO_GRANDE_DEMAIS")
    @ApiResponse(responseCode = "503", description = "ARMAZENAMENTO_NAO_CONFIGURADO ou ARMAZENAMENTO_INDISPONIVEL")
    ContaResponse enviarFoto(@RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        return ContaResponse.de(minhaConta.enviarFoto(autoria.usuarioAtual(), arquivo.getInputStream()));
    }

    @GetMapping(
            path = "/foto",
            produces = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE})
    @Operation(operationId = "obterMinhaFoto", summary = "A própria foto; 404 sem foto")
    ResponseEntity<InputStreamResource> foto() {
        return minhaConta
                .foto(autoria.usuarioAtual())
                .map(MinhaContaController::imagem)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/foto")
    @Operation(operationId = "removerMinhaFoto", summary = "Remove a própria foto")
    ResponseEntity<Void> removerFoto() {
        minhaConta.removerFoto(autoria.usuarioAtual());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/preferencias")
    @Operation(operationId = "obterMinhasPreferencias", summary = "Preferências pessoais (tema)")
    PreferenciasResponse preferencias() {
        return new PreferenciasResponse(minhaConta.tema(autoria.usuarioAtual()).orElse(null));
    }

    @PutMapping(path = "/preferencias", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "definirMinhasPreferencias", summary = "Grava o tema: CLARO, ESCURO ou SISTEMA")
    PreferenciasResponse definirPreferencias(@RequestBody PreferenciasRequest corpo) {
        return new PreferenciasResponse(minhaConta.definirTema(autoria.usuarioAtual(), corpo.tema()));
    }

    private static ResponseEntity<InputStreamResource> imagem(Foto foto) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(foto.tipo()))
                .contentLength(foto.objeto().tamanho())
                .cacheControl(CacheControl.noCache().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header("X-Content-Type-Options", "nosniff")
                .body(new InputStreamResource(foto.objeto().conteudo()));
    }
}

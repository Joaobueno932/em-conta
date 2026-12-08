package br.com.emconta.associados.web;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.ClienteAssociados;
import br.com.emconta.associados.cadastro.DocumentosAssociado;
import br.com.emconta.associados.cadastro.DocumentosAssociado.Documento;
import br.com.emconta.associados.cadastro.FalhaCadastro;
import br.com.emconta.associados.cadastro.TipoDocumento;
import br.com.emconta.associados.web.AssociadosApi.DocumentoResponse;
import br.com.emconta.associados.web.AssociadosApi.UsuarioReferenciaResponse;
import br.com.emconta.associados.web.AssociadosApi.VersaoRequest;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Documentos do associado (AT-11/12, NC-04, RV-D, anexos de AD-01). As permissões de cada rota são exigidas
 * na SecurityConfiguration do módulo de acesso.
 */
@RestController
@RequestMapping(path = "/api/v1/associados/{id}/documentos", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Associados", description = "Associados PF/PJ, contatos e unidades consumidoras")
class DocumentosAssociadoController {

    private final DocumentosAssociado documentos;
    private final Autoria autoria;
    private final ClienteAssociados clienteAssociados;
    private final java.time.Clock clock;

    DocumentosAssociadoController(
            DocumentosAssociado documentos,
            Autoria autoria,
            ClienteAssociados clienteAssociados,
            java.time.Clock clock) {
        this.documentos = documentos;
        this.autoria = autoria;
        this.clienteAssociados = clienteAssociados;
        this.clock = clock;
    }

    @PutMapping(path = "/{documentoId}/visibilidade-cliente", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "visibilidadeClienteDocumento",
            summary = "Mostrar ou esconder o documento no app/portal do cliente (associados:enviar-documentos)",
            description = """
                    Marca (ou desmarca) o documento como visível ao cliente na API do cliente \
                    (`GET /api/v1/cliente/documentos`). Só a visibilidade muda; o arquivo continua o mesmo. A mudança \
                    entra no histórico do associado. Documento removido ou de outro associado: 404. Permissão \
                    `associados:enviar-documentos`.""")
    @ApiResponse(responseCode = "204", description = "Visibilidade definida")
    @ApiResponse(responseCode = "404", description = "DOCUMENTO_NAO_ENCONTRADO")
    ResponseEntity<Void> visibilidadeCliente(
            @PathVariable long id,
            @PathVariable long documentoId,
            @RequestBody AssociadosApi.VisibilidadeClienteRequest corpo) {
        if (!clienteAssociados.definirVisibilidade(
                id, documentoId, corpo.visivel(), autoria.usuarioAtual(), clock.instant())) {
            throw FalhaCadastro.naoEncontrado("DOCUMENTO_NAO_ENCONTRADO", "Documento não encontrado.");
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @Operation(
            operationId = "listarDocumentosAssociado",
            summary = "Documentos do associado, do mais recente ao mais antigo (associados:consultar-documentos)")
    List<DocumentoResponse> listar(@PathVariable long id) {
        List<Documento> lista = documentos.listar(id);
        Map<Long, String> nomes =
                autoria.nomes(lista.stream().map(Documento::enviadoPor).collect(Collectors.toSet()));
        return lista.stream().map(d -> resposta(d, nomes)).toList();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            operationId = "enviarDocumentoAssociado",
            summary = "Envia PDF, JPG ou PNG até 10 MB, de um tipo da lista (associados:enviar-documentos)")
    @ApiResponse(responseCode = "201", description = "Documento registrado")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS ou ARQUIVO_INVALIDO (formato, extensão, vazio)")
    @ApiResponse(responseCode = "404", description = "ASSOCIADO_NAO_ENCONTRADO ou UC_NAO_ENCONTRADA")
    @ApiResponse(responseCode = "413", description = "ARQUIVO_MUITO_GRANDE")
    @ApiResponse(responseCode = "503", description = "ARMAZENAMENTO_NAO_CONFIGURADO ou ARMAZENAMENTO_INDISPONIVEL")
    ResponseEntity<DocumentoResponse> enviar(
            @PathVariable long id,
            @RequestPart("arquivo") MultipartFile arquivo,
            @Schema(implementation = TipoDocumento.class) @RequestPart("tipo") String tipo,
            @RequestPart(name = "descricao", required = false) @Size(max = 1000) String descricao,
            @Schema(type = "integer", format = "int64") @RequestPart(name = "ucId", required = false) String ucId)
            throws IOException {
        long autor = autoria.usuarioAtual();
        Documento documento = documentos.enviar(
                autor,
                id,
                new DocumentosAssociado.Envio(
                        tipo(tipo), descricao, ucId(ucId), arquivo.getOriginalFilename(), arquivo.getInputStream()));
        Map<Long, String> nomes = autoria.nomes(List.of(autor));
        return ResponseEntity.status(HttpStatus.CREATED).body(resposta(documento, nomes));
    }

    /**
     * Conteúdo, em streaming do armazenamento privado. Cabeçalhos impedem interpretar o arquivo como outra
     * coisa: tipo do formato conferido no envio, {@code nosniff}, CSP restritiva e nome higienizado.
     */
    @GetMapping(path = "/{documentoId}/conteudo", produces = MediaType.ALL_VALUE)
    @Operation(
            operationId = "conteudoDocumentoAssociado",
            summary = "Arquivo do documento (associados:consultar-documentos)")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = "DOCUMENTO_NAO_ENCONTRADO ou ARQUIVO_NAO_ENCONTRADO")
    void conteudo(
            @PathVariable long id,
            @PathVariable long documentoId,
            @RequestParam(defaultValue = "false") boolean download,
            HttpServletResponse resposta)
            throws IOException {
        Documento documento = documentos.obter(id, documentoId);
        ArmazenamentoObjetos.Objeto objeto = documentos
                .abrir(documento)
                .orElseThrow(() -> FalhaCadastro.naoEncontrado(
                        "ARQUIVO_NAO_ENCONTRADO", "O arquivo não foi encontrado no armazenamento."));
        try (objeto) {
            resposta.setStatus(HttpStatus.OK.value());
            resposta.setContentType(documento.formato().tipoConteudo());
            if (objeto.tamanho() >= 0) {
                resposta.setContentLengthLong(objeto.tamanho());
            }
            resposta.setHeader("X-Content-Type-Options", "nosniff");
            resposta.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
            resposta.setHeader(
                    "Content-Security-Policy",
                    "default-src 'none'; img-src 'self'; object-src 'self'; frame-ancestors 'self'");
            resposta.setHeader(
                    HttpHeaders.CONTENT_DISPOSITION,
                    (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                            .filename(documento.nomeArquivo(), StandardCharsets.UTF_8)
                            .build()
                            .toString());
            try (InputStream entrada = objeto.conteudo();
                    OutputStream saida = resposta.getOutputStream()) {
                entrada.transferTo(saida);
            }
        }
    }

    @PostMapping(path = "/{documentoId}/remocao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "removerDocumentoAssociado",
            summary = "Remove da lista; o registro e o arquivo continuam guardados (associados:enviar-documentos)")
    @ApiResponse(responseCode = "204", description = "Documento removido")
    @ApiResponse(responseCode = "409", description = "CONFLITO_CONCORRENTE: versão desatualizada")
    ResponseEntity<Void> remover(
            @PathVariable long id, @PathVariable long documentoId, @Valid @RequestBody VersaoRequest corpo) {
        documentos.remover(autoria.usuarioAtual(), id, documentoId, corpo.versao());
        return ResponseEntity.noContent().build();
    }

    private static TipoDocumento tipo(String valor) {
        try {
            return valor == null || valor.isBlank() ? null : TipoDocumento.valueOf(valor.strip());
        } catch (IllegalArgumentException e) {
            throw FalhaCadastro.campoInvalido("tipo", "Tipo de documento inválido.");
        }
    }

    private static Long ucId(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(valor.strip());
        } catch (NumberFormatException e) {
            throw FalhaCadastro.campoInvalido("ucId", "UC inválida.");
        }
    }

    private static DocumentoResponse resposta(Documento d, Map<Long, String> nomes) {
        return new DocumentoResponse(
                d.id(),
                d.tipo(),
                d.tipo().rotulo(),
                d.descricao(),
                d.ucId(),
                d.ucNumero(),
                d.nomeArquivo(),
                d.formato(),
                d.tamanho(),
                d.enviadoEm(),
                new UsuarioReferenciaResponse(
                        d.enviadoPor(), nomes.getOrDefault(d.enviadoPor(), "Usuário #" + d.enviadoPor())),
                d.versao(),
                d.visivelCliente());
    }
}

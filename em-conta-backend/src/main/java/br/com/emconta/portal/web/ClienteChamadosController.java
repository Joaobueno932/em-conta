package br.com.emconta.portal.web;

import br.com.emconta.associados.ClienteAssociados;
import br.com.emconta.atendimento.ChamadosCliente;
import br.com.emconta.portal.nucleo.AuditoriaCliente;
import br.com.emconta.portal.nucleo.ContasCliente;
import br.com.emconta.portal.nucleo.FalhaCliente;
import br.com.emconta.portal.web.ClienteApi.AnexoResponse;
import br.com.emconta.portal.web.ClienteApi.ChamadoDetalheResponse;
import br.com.emconta.portal.web.ClienteApi.ChamadoResponse;
import br.com.emconta.portal.web.ClienteApi.MensagemRequest;
import br.com.emconta.portal.web.ClienteApi.MensagemResponse;
import br.com.emconta.portal.web.ClienteApi.NovoChamadoRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Chamados do cliente (RN-APP-05): entram na fila do atendimento como canal APP, com as mesmas regras; a equipe
 * responde pela tela que já usa. O cliente abre, acompanha, escreve e envia anexos.
 */
@RestController
@RequestMapping(path = "/api/v1/cliente/chamados", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Cliente: chamados", description = "Abrir e acompanhar chamados (fila do atendimento, canal APP)")
@SecurityRequirement(name = "bearerCliente")
class ClienteChamadosController {

    static final String EQUIPE = "Equipe Em Conta";

    private final ChamadosCliente chamados;
    private final ClienteAssociados associados;
    private final ContasCliente contas;
    private final AuditoriaCliente auditoria;

    ClienteChamadosController(
            ChamadosCliente chamados, ClienteAssociados associados, ContasCliente contas, AuditoriaCliente auditoria) {
        this.chamados = chamados;
        this.associados = associados;
        this.contas = contas;
        this.auditoria = auditoria;
    }

    @GetMapping
    @Operation(operationId = "clienteChamados", summary = "Chamados", description = """
                    Chamados do associado ativo, do mais recente (até 200), abertos por qualquer pessoa com acesso a \
                    ele. """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "200", description = "Chamados")
    List<ChamadoResponse> listar() {
        List<ChamadosCliente.Chamado> lista = chamados.listar(Cliente.associado());
        Map<Long, String> nomes = new HashMap<>();
        return lista.stream().map(c -> chamado(c, nomes)).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "clienteAbrirChamado",
            summary = "Abrir chamado",
            description = """
                    Abre um chamado com a primeira mensagem (1 a 4096 caracteres). Ele entra na fila do atendimento \
                    como AGUARDANDO, canal APP, já ligado ao associado. Um chamado em andamento por associado: com outro \
                    aberto, 409 `CHAMADO_EM_ANDAMENTO` (escreva nele). """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "201", description = "Chamado aberto")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (texto)")
    @ApiResponse(responseCode = "409", description = "CHAMADO_EM_ANDAMENTO")
    ChamadoDetalheResponse abrir(@RequestBody NovoChamadoRequest corpo) {
        var cliente = Cliente.atual();
        long associado = Cliente.associado();
        String nomeAssociado =
                associados.dados(associado).map(ClienteAssociados.Dados::nome).orElse(null);
        long id = chamados.abrir(cliente.contaId(), associado, nomeAssociado, corpo.texto());
        auditoria.registrar(cliente.contaId(), associado, "CHAMADO_ABERTO", "chamado " + id, null);
        return detalhe(associado, id);
    }

    @GetMapping("/{id}")
    @Operation(
            operationId = "clienteChamado",
            summary = "Chamado com mensagens",
            description = """
                    O chamado e as mensagens visíveis ao cliente: as dele e as respostas da equipe (notas internas \
                    nunca aparecem). Chamado de outro associado: 404. """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "200", description = "Chamado")
    @ApiResponse(responseCode = "404", description = "CHAMADO_NAO_ENCONTRADO")
    ChamadoDetalheResponse obter(@PathVariable long id) {
        return detalhe(Cliente.associado(), id);
    }

    @PostMapping(path = "/{id}/mensagens", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "clienteEscreverNoChamado",
            summary = "Escrever no chamado",
            description = """
                    Nova mensagem do cliente no chamado em andamento. Chamado encerrado é somente leitura: 409 \
                    `CHAMADO_ENCERRADO` (abra outro). """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "201", description = "Mensagem registrada; devolve o chamado atualizado")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (texto)")
    @ApiResponse(responseCode = "404", description = "CHAMADO_NAO_ENCONTRADO")
    @ApiResponse(responseCode = "409", description = "CHAMADO_ENCERRADO")
    ChamadoDetalheResponse escrever(@PathVariable long id, @RequestBody MensagemRequest corpo) {
        var cliente = Cliente.atual();
        long associado = Cliente.associado();
        chamados.responder(cliente.contaId(), associado, id, corpo.texto());
        auditoria.registrar(cliente.contaId(), associado, "CHAMADO_MENSAGEM", "chamado " + id, null);
        return detalhe(associado, id);
    }

    @PostMapping(path = "/{id}/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "clienteAnexarNoChamado",
            summary = "Enviar anexo no chamado",
            description = """
                    Envia um arquivo (imagem, PDF, planilha, áudio ou vídeo, nos formatos e limites do atendimento) com \
                    legenda opcional. Tipo, extensão, assinatura do arquivo e tamanho são conferidos antes de gravar. \
                    Chamado encerrado: 409. """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "201", description = "Anexo registrado; devolve o chamado atualizado")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (arquivo ou legenda)")
    @ApiResponse(responseCode = "404", description = "CHAMADO_NAO_ENCONTRADO")
    @ApiResponse(responseCode = "409", description = "CHAMADO_ENCERRADO")
    @ApiResponse(responseCode = "413", description = "ARQUIVO_MUITO_GRANDE")
    @ApiResponse(responseCode = "503", description = "ARMAZENAMENTO_NAO_CONFIGURADO ou ARMAZENAMENTO_INDISPONIVEL")
    ChamadoDetalheResponse anexar(
            @PathVariable long id,
            @RequestPart("arquivo") MultipartFile arquivo,
            @RequestParam(required = false) String legenda)
            throws IOException {
        var cliente = Cliente.atual();
        long associado = Cliente.associado();
        chamados.anexar(
                cliente.contaId(),
                associado,
                id,
                new ChamadosCliente.Arquivo(
                        arquivo.getOriginalFilename(), arquivo.getContentType(), arquivo.getInputStream()),
                legenda);
        auditoria.registrar(cliente.contaId(), associado, "CHAMADO_ANEXO", "chamado " + id, null);
        return detalhe(associado, id);
    }

    @GetMapping(path = "/{id}/anexos/{anexoId}", produces = MediaType.ALL_VALUE)
    @Operation(
            operationId = "clienteArquivoAnexoChamado",
            summary = "Baixar anexo do chamado",
            description = """
                    Arquivo de um anexo do chamado (do cliente ou da equipe), em streaming e como anexo, com tipo fixo \
                    e `nosniff`. Anexo de outro chamado ou associado: 404. """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = "ANEXO_NAO_ENCONTRADO")
    void baixarAnexo(@PathVariable long id, @PathVariable long anexoId, HttpServletResponse resposta)
            throws IOException {
        long associado = Cliente.associado();
        var anexo = chamados.anexo(associado, id, anexoId).orElseThrow(ClienteChamadosController::anexoNaoEncontrado);
        var objeto = chamados.abrir(anexo).orElseThrow(ClienteChamadosController::anexoNaoEncontrado);
        Cliente.arquivo(resposta, objeto, anexo.mime(), anexo.nome());
    }

    private ChamadoDetalheResponse detalhe(long associado, long id) {
        var chamado = chamados.obter(associado, id)
                .orElseThrow(() -> FalhaCliente.naoEncontrado("CHAMADO_NAO_ENCONTRADO", "Chamado não encontrado."));
        Map<Long, String> nomes = new HashMap<>();
        return new ChamadoDetalheResponse(
                chamado(chamado, nomes),
                chamados.mensagens(associado, id).stream()
                        .map(m -> new MensagemResponse(
                                m.id(),
                                m.direcao(),
                                m.tipo(),
                                m.texto(),
                                m.criadaEm(),
                                "ENTRADA".equals(m.direcao()) ? nome(m.autorContaId(), nomes) : EQUIPE,
                                m.anexo() == null
                                        ? null
                                        : new AnexoResponse(
                                                m.anexo().id(),
                                                m.anexo().categoria(),
                                                m.anexo().mime(),
                                                m.anexo().nome(),
                                                m.anexo().tamanho())))
                        .toList());
    }

    private ChamadoResponse chamado(ChamadosCliente.Chamado c, Map<Long, String> nomes) {
        return new ChamadoResponse(
                c.id(),
                "ATD-%06d".formatted(c.id()),
                c.situacao(),
                c.abertoEm(),
                c.encerradoEm(),
                c.ultimaMensagemEm(),
                c.resumo(),
                c.abertoPorConta() == null ? null : nome(c.abertoPorConta(), nomes));
    }

    private String nome(Long conta, Map<Long, String> nomes) {
        if (conta == null) {
            return "Cliente";
        }
        return nomes.computeIfAbsent(
                conta, id -> contas.conta(id).map(ContasCliente.Conta::nome).orElse("Cliente"));
    }

    private static FalhaCliente anexoNaoEncontrado() {
        return FalhaCliente.naoEncontrado("ANEXO_NAO_ENCONTRADO", "Anexo não encontrado.");
    }
}

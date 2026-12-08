package br.com.emconta.portal.web;

import br.com.emconta.associados.ClienteAssociados;
import br.com.emconta.contratos.ContratosCliente;
import br.com.emconta.faturamento.FaturamentoCliente;
import br.com.emconta.portal.nucleo.AuditoriaCliente;
import br.com.emconta.portal.nucleo.ContasCliente;
import br.com.emconta.portal.nucleo.FalhaCliente;
import br.com.emconta.portal.nucleo.Mascaras;
import br.com.emconta.portal.nucleo.TermosCliente;
import br.com.emconta.portal.web.ClienteApi.AceiteTermosRequest;
import br.com.emconta.portal.web.ClienteApi.AcessoAssociadoResponse;
import br.com.emconta.portal.web.ClienteApi.AssociadoResponse;
import br.com.emconta.portal.web.ClienteApi.CobrancaResponse;
import br.com.emconta.portal.web.ClienteApi.ContaResponse;
import br.com.emconta.portal.web.ClienteApi.ContatoResponse;
import br.com.emconta.portal.web.ClienteApi.ContratoDetalheResponse;
import br.com.emconta.portal.web.ClienteApi.ContratoResponse;
import br.com.emconta.portal.web.ClienteApi.DocumentoResponse;
import br.com.emconta.portal.web.ClienteApi.EnderecoResponse;
import br.com.emconta.portal.web.ClienteApi.EnergiaResponse;
import br.com.emconta.portal.web.ClienteApi.EnergiaResumoResponse;
import br.com.emconta.portal.web.ClienteApi.EventoContratoResponse;
import br.com.emconta.portal.web.ClienteApi.FaturaResponse;
import br.com.emconta.portal.web.ClienteApi.MeusDadosResponse;
import br.com.emconta.portal.web.ClienteApi.TermosResponse;
import br.com.emconta.portal.web.ClienteApi.UcResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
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
 * Consulta do cliente: meus dados, termos, UCs, faturas, cobranças, contratos, documentos e energia. Tudo do
 * associado ativo do token; id de outro associado responde 404 como se não existisse.
 */
@RestController
@RequestMapping(path = "/api/v1/cliente", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Cliente: dados", description = "Dados do associado ativo do cliente (somente leitura)")
@SecurityRequirement(name = "bearerCliente")
class ClienteDadosController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ClienteDadosController.class);

    static final String NAO_ENCONTRADO = "Não encontrado entre os dados deste associado.";

    private final ContasCliente contas;
    private final TermosCliente termos;
    private final ClienteAssociados associados;
    private final FaturamentoCliente faturamento;
    private final ContratosCliente contratos;
    private final AuditoriaCliente auditoria;

    ClienteDadosController(
            ContasCliente contas,
            TermosCliente termos,
            ClienteAssociados associados,
            FaturamentoCliente faturamento,
            ContratosCliente contratos,
            AuditoriaCliente auditoria) {
        this.contas = contas;
        this.termos = termos;
        this.associados = associados;
        this.faturamento = faturamento;
        this.contratos = contratos;
        this.auditoria = auditoria;
    }

    // ------------------------------------------------------------------ conta e termos

    @GetMapping("/eu")
    @Operation(operationId = "clienteMeusDados", summary = "Meus dados", description = """
                    A conta da pessoa (nome, e-mail, CPF mascarado, situação dos termos), a lista de associados que \
                    ela acompanha e, se houver associado ativo, os dados dele (nome, documento, endereço, contatos) e \
                    o papel da pessoa nele. Funciona com termos pendentes e sem associado ativo.""")
    @ApiResponse(responseCode = "200", description = "Dados da conta")
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO ou TOKEN_INVALIDO")
    MeusDadosResponse eu() {
        var cliente = Cliente.atual();
        var conta = contas.conta(cliente.contaId())
                .orElseThrow(() -> FalhaCliente.naoAutenticado("TOKEN_INVALIDO", "Conta não encontrada."));
        AssociadoResponse associado = cliente.associadoId() == null
                ? null
                : associados
                        .dados(cliente.associadoId())
                        .map(d -> new AssociadoResponse(
                                d.id(),
                                d.tipo(),
                                d.nome(),
                                d.nomeFantasia(),
                                d.documentoFormatado(),
                                new EnderecoResponse(
                                        d.endereco().cep(),
                                        d.endereco().logradouro(),
                                        d.endereco().numero(),
                                        d.endereco().complemento(),
                                        d.endereco().bairro(),
                                        d.endereco().cidade(),
                                        d.endereco().uf()),
                                d.contatos().stream()
                                        .map(c -> new ContatoResponse(c.nome(), c.email(), c.telefone()))
                                        .toList(),
                                cliente.papel().name()))
                        .orElse(null);
        log.info(
                "API do cliente: meus dados consultados pela conta {} (CPF {}, associado {})",
                conta.id(),
                Mascaras.cpf(conta.cpf()),
                associado == null ? "-" : Mascaras.documento(associado.documento()));
        return new MeusDadosResponse(
                new ContaResponse(
                        conta.id(),
                        conta.nome(),
                        conta.email(),
                        Mascaras.cpf(conta.cpf()),
                        conta.termosVersao(),
                        cliente.termosPendentes()),
                associado,
                contas.acessos(cliente.contaId()).stream()
                        .map(AcessoAssociadoResponse::de)
                        .toList());
    }

    @GetMapping("/termos")
    @Operation(
            operationId = "clienteTermos",
            summary = "Termos de uso e política de privacidade vigentes",
            security = {},
            description = """
                    Versão vigente dos termos de uso e da política de privacidade (LGPD), para exibir antes do aceite. \
                    Pública. Enquanto não houver texto publicado pela equipe, 404 e nenhuma conta pode ser criada.""")
    @ApiResponse(responseCode = "200", description = "Termos vigentes")
    @ApiResponse(responseCode = "404", description = "TERMOS_NAO_PUBLICADOS")
    TermosResponse termos() {
        return termos.vigente()
                .map(t -> new TermosResponse(t.versao(), t.texto(), t.publicadaEm()))
                .orElseThrow(() -> FalhaCliente.naoEncontrado(
                        "TERMOS_NAO_PUBLICADOS", "Os termos de uso ainda não foram publicados."));
    }

    @PostMapping(path = "/termos/aceite", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "clienteAceitarTermos", summary = "Aceitar os termos vigentes", description = """
                    Registra o aceite da versão vigente com data e IP (LGPD). Exigido no primeiro acesso e a cada nova \
                    versão: até lá, as rotas de dados respondem 403 `TERMOS_PENDENTES`. A versão informada precisa ser \
                    a vigente.""")
    @ApiResponse(responseCode = "204", description = "Aceite registrado")
    @ApiResponse(responseCode = "401", description = "TOKEN_INVALIDO")
    @ApiResponse(responseCode = "409", description = "TERMOS_DESATUALIZADOS")
    @ApiResponse(responseCode = "503", description = "TERMOS_NAO_PUBLICADOS")
    ResponseEntity<Void> aceitarTermos(@RequestBody AceiteTermosRequest corpo, HttpServletRequest request) {
        contas.aceitarTermos(Cliente.atual().contaId(), corpo.versao(), Cliente.ip(request));
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------ UCs e faturas

    @GetMapping("/ucs")
    @Operation(
            operationId = "clienteUcs",
            summary = "Unidades consumidoras",
            description = "UCs do associado ativo. " + PADRAO)
    @ApiResponse(responseCode = "200", description = "UCs")
    @ApiResponse(responseCode = "401", description = "TOKEN_INVALIDO")
    @ApiResponse(responseCode = "403", description = "TERMOS_PENDENTES")
    @ApiResponse(responseCode = "409", description = "ASSOCIADO_NAO_SELECIONADO")
    List<UcResponse> ucs() {
        return associados.ucs(Cliente.associado()).stream()
                .map(ClienteDadosController::uc)
                .toList();
    }

    @GetMapping("/ucs/{id}")
    @Operation(
            operationId = "clienteUc",
            summary = "Unidade consumidora",
            description = "Uma UC do associado ativo; de outro associado, 404. " + PADRAO)
    @ApiResponse(responseCode = "200", description = "UC")
    @ApiResponse(responseCode = "404", description = "NAO_ENCONTRADO")
    UcResponse uc(@PathVariable long id) {
        return associados
                .uc(Cliente.associado(), id)
                .map(ClienteDadosController::uc)
                .orElseThrow(ClienteDadosController::naoEncontrado);
    }

    @GetMapping("/faturas")
    @Operation(operationId = "clienteFaturas", summary = "Faturas da concessionária", description = """
                    Faturas da concessionária das UCs do associado ativo: só a versão vigente e já conferida pela \
                    equipe, da mais recente. Filtro opcional por UC. """ + PADRAO)
    @ApiResponse(responseCode = "200", description = "Faturas")
    List<FaturaResponse> faturas(@RequestParam(required = false) Long ucId) {
        return faturamento.faturas(Cliente.associado(), ucId).stream()
                .map(f -> new FaturaResponse(
                        f.id(),
                        f.ucId(),
                        f.ucNumero(),
                        f.competencia(),
                        f.valorConta(),
                        f.vencimento(),
                        f.leituraInicio(),
                        f.leituraFim(),
                        f.consumoKwh(),
                        f.energiaCompensadaKwh(),
                        f.temPdf()))
                .toList();
    }

    @GetMapping(path = "/faturas/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(
            operationId = "clientePdfFatura",
            summary = "PDF da fatura da concessionária",
            description = """
                    Arquivo original da fatura (PDF), em streaming. Só de fatura vigente e conferida do associado \
                    ativo; fatura inserida à mão não tem PDF (404). O download fica na trilha da conta. """ + PADRAO)
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = "NAO_ENCONTRADO ou ARQUIVO_NAO_ENCONTRADO")
    void pdfFatura(@PathVariable long id, HttpServletResponse resposta) throws IOException {
        long associado = Cliente.associado();
        var arquivo = faturamento.arquivoFatura(associado, id).orElseThrow(ClienteDadosController::naoEncontrado);
        var objeto = faturamento
                .abrir(arquivo)
                .orElseThrow(() -> FalhaCliente.naoEncontrado("ARQUIVO_NAO_ENCONTRADO", "Arquivo não encontrado."));
        auditoria.registrar(Cliente.atual().contaId(), associado, "FATURA_BAIXADA", "fatura " + id, null);
        Cliente.arquivo(resposta, objeto, MediaType.APPLICATION_PDF_VALUE, arquivo.nome());
    }

    // ------------------------------------------------------------------ cobranças

    @GetMapping("/cobrancas")
    @Operation(operationId = "clienteCobrancas", summary = "Cobranças", description = """
                    Cobranças do associado ativo que a equipe disponibilizou. Nunca aparecem as em processamento, com \
                    falha ou com emissão incerta (podem não ter boleto válido). Linha digitável, código de barras, Pix \
                    e PDF só enquanto a cobrança pode ser paga (AGUARDANDO, VENCIDA ou PARCIAL); a situação é a \
                    atualizada pela Solução 360. """ + PADRAO)
    @ApiResponse(responseCode = "200", description = "Cobranças")
    List<CobrancaResponse> cobrancas() {
        return faturamento.cobrancas(Cliente.associado()).stream()
                .map(ClienteDadosController::cobranca)
                .toList();
    }

    @GetMapping("/cobrancas/{id}")
    @Operation(
            operationId = "clienteCobranca",
            summary = "Cobrança",
            description = "Uma cobrança visível do associado ativo (mesmas regras da lista); senão, 404. " + PADRAO)
    @ApiResponse(responseCode = "200", description = "Cobrança")
    @ApiResponse(responseCode = "404", description = "NAO_ENCONTRADO")
    CobrancaResponse cobranca(@PathVariable long id) {
        CobrancaResponse c = faturamento
                .cobranca(Cliente.associado(), id)
                .map(ClienteDadosController::cobranca)
                .orElseThrow(ClienteDadosController::naoEncontrado);
        log.info(
                "API do cliente: cobrança {} consultada pela conta {} (linha digitável {}, Pix {})",
                id,
                Cliente.atual().contaId(),
                Mascaras.linhaDigitavel(c.linhaDigitavel()),
                Mascaras.pix(c.pixCopiaCola()));
        return c;
    }

    @GetMapping(path = "/cobrancas/{id}/boleto", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(operationId = "clienteBoleto", summary = "PDF do boleto", description = """
                    PDF do boleto, obtido na Solução 360 na hora. Só de cobrança visível e ainda pagável do associado \
                    ativo (senão, 404). Solução 360 fora do ar: 503 `S360_INDISPONIVEL`. O download fica na trilha da \
                    conta. """ + PADRAO)
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = "NAO_ENCONTRADO")
    @ApiResponse(responseCode = "503", description = "S360_INDISPONIVEL")
    ResponseEntity<byte[]> boleto(@PathVariable long id) {
        long associado = Cliente.associado();
        byte[] pdf = faturamento.boleto(associado, id).orElseThrow(ClienteDadosController::naoEncontrado);
        auditoria.registrar(Cliente.atual().contaId(), associado, "BOLETO_BAIXADO", "cobrança " + id, null);
        return Cliente.pdf(pdf, "boleto-" + id + ".pdf");
    }

    // ------------------------------------------------------------------ contratos e documentos

    @GetMapping("/contratos")
    @Operation(operationId = "clienteContratos", summary = "Contratos", description = """
                    Contratos do associado ativo já enviados para assinatura (rascunhos internos ficam de fora), com a \
                    situação atual. """ + PADRAO)
    @ApiResponse(responseCode = "200", description = "Contratos")
    List<ContratoResponse> contratos() {
        return contratos.listar(Cliente.associado()).stream()
                .map(ClienteDadosController::contrato)
                .toList();
    }

    @GetMapping("/contratos/{id}")
    @Operation(operationId = "clienteContrato", summary = "Contrato com histórico", description = """
                    Contrato e o histórico pertinente ao cliente: envio, assinaturas, recusa, conclusão e cancelamento \
                    (lembretes e falhas internas ficam de fora). """ + PADRAO)
    @ApiResponse(responseCode = "200", description = "Contrato")
    @ApiResponse(responseCode = "404", description = "NAO_ENCONTRADO")
    ContratoDetalheResponse contrato(@PathVariable long id) {
        long associado = Cliente.associado();
        var contrato = contratos.obter(associado, id).orElseThrow(ClienteDadosController::naoEncontrado);
        return new ContratoDetalheResponse(
                contrato(contrato),
                contratos.eventos(associado, id).stream()
                        .map(e -> new EventoContratoResponse(e.tipo(), e.ocorridoEm()))
                        .toList());
    }

    @GetMapping(path = "/contratos/{id}/documento", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(
            operationId = "clienteDocumentoContrato",
            summary = "PDF do contrato",
            description = "PDF gerado do contrato do associado ativo. O download fica na trilha da conta. " + PADRAO)
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = "NAO_ENCONTRADO")
    ResponseEntity<byte[]> documentoContrato(@PathVariable long id) {
        long associado = Cliente.associado();
        byte[] pdf = contratos.documento(associado, id).orElseThrow(ClienteDadosController::naoEncontrado);
        auditoria.registrar(Cliente.atual().contaId(), associado, "CONTRATO_BAIXADO", "contrato " + id, null);
        return Cliente.pdf(pdf, "contrato-" + id + ".pdf");
    }

    @GetMapping("/documentos")
    @Operation(operationId = "clienteDocumentos", summary = "Documentos autorizados", description = """
                    Documentos do associado que a equipe marcou como visíveis ao cliente (os demais documentos do \
                    cadastro não aparecem). """ + PADRAO)
    @ApiResponse(responseCode = "200", description = "Documentos")
    List<DocumentoResponse> documentos() {
        return associados.documentosVisiveis(Cliente.associado()).stream()
                .map(d -> new DocumentoResponse(
                        d.id(), d.tipo(), d.descricao(), d.nomeArquivo(), d.formato(), d.tamanho(), d.enviadoEm()))
                .toList();
    }

    @GetMapping(path = "/documentos/{id}/arquivo", produces = MediaType.ALL_VALUE)
    @Operation(
            operationId = "clienteArquivoDocumento",
            summary = "Arquivo de um documento autorizado",
            description = """
                    Arquivo (PDF, JPG ou PNG) de um documento visível do associado ativo, em streaming e como anexo. O \
                    download fica na trilha da conta. """ + PADRAO)
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = "NAO_ENCONTRADO ou ARQUIVO_NAO_ENCONTRADO")
    void arquivoDocumento(@PathVariable long id, HttpServletResponse resposta) throws IOException {
        long associado = Cliente.associado();
        var documento = associados.documentoVisivel(associado, id).orElseThrow(ClienteDadosController::naoEncontrado);
        var objeto = associados
                .abrir(documento)
                .orElseThrow(() -> FalhaCliente.naoEncontrado("ARQUIVO_NAO_ENCONTRADO", "Arquivo não encontrado."));
        auditoria.registrar(Cliente.atual().contaId(), associado, "DOCUMENTO_BAIXADO", "documento " + id, null);
        String mime = switch (documento.formato()) {
            case "JPG" -> MediaType.IMAGE_JPEG_VALUE;
            case "PNG" -> MediaType.IMAGE_PNG_VALUE;
            default -> MediaType.APPLICATION_PDF_VALUE;
        };
        Cliente.arquivo(resposta, objeto, mime, documento.nomeArquivo());
    }

    // ------------------------------------------------------------------ energia

    @GetMapping("/energia")
    @Operation(operationId = "clienteEnergia", summary = "Dados energéticos", description = """
                    Consumo e energia compensada por UC e competência, vindos das faturas da concessionária \
                    conferidas, com a origem e quando foram atualizados (RN-APP-03). Créditos, saldo e geração \
                    dependem do módulo de geração, ainda não entregue, e vêm listados em `pendentesModuloGeracao`. \
                    """ + PADRAO)
    @ApiResponse(responseCode = "200", description = "Dados energéticos disponíveis")
    EnergiaResumoResponse energia() {
        return new EnergiaResumoResponse(
                faturamento.energia(Cliente.associado()).stream()
                        .map(e -> new EnergiaResponse(
                                e.ucId(),
                                e.ucNumero(),
                                e.competencia(),
                                e.consumoKwh(),
                                e.energiaCompensadaKwh(),
                                "FATURA_CONCESSIONARIA",
                                e.atualizadoEm()))
                        .toList(),
                List.of("creditos", "saldo", "geracao"));
    }

    // ------------------------------------------------------------------ apoio

    static final String PADRAO =
            "Exige token de acesso, termos aceitos (senão 403 `TERMOS_PENDENTES`) e associado ativo"
                    + " (senão 409 `ASSOCIADO_NAO_SELECIONADO`).";

    static FalhaCliente naoEncontrado() {
        return FalhaCliente.naoEncontrado("NAO_ENCONTRADO", NAO_ENCONTRADO);
    }

    private static UcResponse uc(ClienteAssociados.Uc u) {
        return new UcResponse(u.id(), u.concessionaria(), u.numero(), u.denominacao(), u.endereco());
    }

    private static CobrancaResponse cobranca(FaturamentoCliente.Cobranca c) {
        return new CobrancaResponse(
                c.id(),
                c.codigo(),
                c.ucId(),
                c.ucNumero(),
                c.competencia(),
                c.situacao(),
                c.valor(),
                c.vencimento(),
                c.energiaKwh(),
                c.linhaDigitavel(),
                c.codigoBarras(),
                c.pixCopiaCola(),
                c.pdfDisponivel(),
                c.valorPago(),
                c.dataPagamento(),
                c.faturaSubstituida(),
                c.disponibilizadaEm());
    }

    private static ContratoResponse contrato(ContratosCliente.Contrato c) {
        return new ContratoResponse(
                c.id(), c.tipo(), c.modelo(), c.situacao(), c.enviadoEm(), c.concluidoEm(), c.canceladoEm(), c.ucs());
    }
}

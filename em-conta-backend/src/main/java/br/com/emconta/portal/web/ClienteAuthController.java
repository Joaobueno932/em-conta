package br.com.emconta.portal.web;

import br.com.emconta.portal.nucleo.AutocadastroCliente;
import br.com.emconta.portal.nucleo.ContasCliente;
import br.com.emconta.portal.nucleo.ConvitesCliente;
import br.com.emconta.portal.nucleo.FalhaCliente;
import br.com.emconta.portal.web.ClienteApi.AssociadoAtivoRequest;
import br.com.emconta.portal.web.ClienteApi.AutocadastroRequest;
import br.com.emconta.portal.web.ClienteApi.CodigoRequest;
import br.com.emconta.portal.web.ClienteApi.CodigoResponse;
import br.com.emconta.portal.web.ClienteApi.ConclusaoCadastroRequest;
import br.com.emconta.portal.web.ClienteApi.ConviteAceiteRequest;
import br.com.emconta.portal.web.ClienteApi.ConviteConsultaRequest;
import br.com.emconta.portal.web.ClienteApi.ConviteResponse;
import br.com.emconta.portal.web.ClienteApi.LoginRequest;
import br.com.emconta.portal.web.ClienteApi.RefreshRequest;
import br.com.emconta.portal.web.ClienteApi.SenhaRequest;
import br.com.emconta.portal.web.ClienteApi.SessaoResponse;
import br.com.emconta.portal.web.ClienteApi.TokenCadastroResponse;
import br.com.emconta.portal.web.ClienteApi.VerificacaoRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Autenticação da API do cliente: login, código, renovação, associado ativo, autocadastro e convite. */
@RestController
@RequestMapping(path = "/api/v1/cliente/auth", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Cliente: autenticação", description = "Login, sessão, autocadastro e convite do app/portal do cliente")
class ClienteAuthController {

    static final String MENSAGEM_CODIGO = "Se houver cadastro, enviamos um código para o contato registrado.";

    private final ContasCliente contas;
    private final AutocadastroCliente autocadastro;
    private final ConvitesCliente convites;

    ClienteAuthController(ContasCliente contas, AutocadastroCliente autocadastro, ConvitesCliente convites) {
        this.contas = contas;
        this.autocadastro = autocadastro;
        this.convites = convites;
    }

    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteLogin",
            summary = "Entrar com e-mail ou CPF e senha",
            security = {},
            description = """
                    Autentica a pessoa pelo e-mail ou CPF da conta e a senha. Pública (sem token).

                    - Com acesso a um só associado, ele já vem ativo no token; com vários, `associadoAtivo` vem vazio \
                    e a pessoa escolhe em `POST /api/v1/cliente/auth/associado-ativo`.
                    - Com `termosPendentes`, só autenticação, termos e "meus dados" funcionam até o aceite.
                    - A resposta de erro é a mesma para pessoa inexistente, senha errada ou conta bloqueada.
                    - Limite: 5 tentativas por e-mail/CPF e 20 por IP a cada 15 minutos; depois, 429 com `Retry-After`.""")
    @ApiResponse(responseCode = "200", description = "Sessão aberta")
    @ApiResponse(responseCode = "401", description = "CREDENCIAIS_INVALIDAS")
    @ApiResponse(responseCode = "429", description = "MUITAS_TENTATIVAS")
    SessaoResponse login(@RequestBody LoginRequest corpo, HttpServletRequest request) {
        return SessaoResponse.de(contas.entrar(corpo.login(), corpo.senha(), Cliente.ip(request)));
    }

    @PostMapping(path = "/codigo", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clientePedirCodigo",
            summary = "Pedir código de acesso por e-mail",
            security = {},
            description = """
                    Envia um código de 6 dígitos, de uso único e válido por 10 minutos, ao e-mail da conta. Pública.

                    A resposta é sempre 200 com o mesmo formato, exista a pessoa ou não: `destinoMascarado` é \
                    fictício e estável quando não há conta, para não revelar quem é cliente. Limite: 5 pedidos por \
                    e-mail/CPF e 20 por IP a cada 15 minutos.""")
    @ApiResponse(responseCode = "200", description = "Pedido registrado (sem dizer se a conta existe)")
    @ApiResponse(responseCode = "429", description = "MUITAS_TENTATIVAS")
    CodigoResponse codigo(@RequestBody CodigoRequest corpo, HttpServletRequest request) {
        return codigo(contas.pedirCodigo(corpo.login(), Cliente.ip(request)));
    }

    @PostMapping(path = "/codigo/verificacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteEntrarComCodigo",
            summary = "Entrar com o código recebido",
            security = {},
            description = """
                    Confere o código da solicitação e abre a sessão. Pública. O código vale uma vez, por 10 minutos e \
                    até 3 tentativas; depois disso é preciso pedir outro.""")
    @ApiResponse(responseCode = "200", description = "Sessão aberta")
    @ApiResponse(responseCode = "401", description = "CODIGO_INVALIDO")
    @ApiResponse(responseCode = "429", description = "MUITAS_TENTATIVAS")
    SessaoResponse verificarCodigo(@RequestBody VerificacaoRequest corpo, HttpServletRequest request) {
        return SessaoResponse.de(contas.entrarComCodigo(corpo.solicitacao(), corpo.codigo(), Cliente.ip(request)));
    }

    @PostMapping(path = "/refresh", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteRenovarSessao",
            summary = "Renovar a sessão (refresh token rotativo)",
            security = {},
            description = """
                    Troca o refresh token por um par novo (token de acesso e refresh). Pública: use mesmo com o token \
                    de acesso expirado. O refresh usado deixa de valer. Reapresentar um refresh já trocado encerra a \
                    sessão inteira (sinal de roubo) e devolve 401. Conta bloqueada ou acesso revogado também encerram.""")
    @ApiResponse(responseCode = "200", description = "Sessão renovada")
    @ApiResponse(responseCode = "401", description = "SESSAO_INVALIDA")
    SessaoResponse renovar(@RequestBody RefreshRequest corpo) {
        return SessaoResponse.de(contas.renovar(corpo.refreshToken()));
    }

    @PostMapping(path = "/logout", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteSair",
            summary = "Sair (revogar a sessão)",
            security = {},
            description = """
                    Revoga o refresh token e todas as renovações dele. Pública e idempotente: token desconhecido também \
                    responde 204. O token de acesso já emitido expira sozinho em poucos minutos.""")
    @ApiResponse(responseCode = "204", description = "Sessão encerrada")
    ResponseEntity<Void> sair(@RequestBody RefreshRequest corpo) {
        contas.sair(corpo.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/associado-ativo", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteEscolherAssociado",
            summary = "Escolher o associado ativo",
            security = @SecurityRequirement(name = "bearerCliente"),
            description = """
                    Para quem tem acesso a mais de um associado: escolhe qual acompanhar e recebe tokens novos (o \
                    refresh informado é consumido). Exige token de acesso. O associado precisa estar entre os acessos \
                    ativos da pessoa; caso contrário, 404.""")
    @ApiResponse(responseCode = "200", description = "Sessão com o novo associado ativo")
    @ApiResponse(responseCode = "401", description = "TOKEN_INVALIDO ou SESSAO_INVALIDA")
    @ApiResponse(responseCode = "404", description = "ASSOCIADO_NAO_ENCONTRADO")
    SessaoResponse escolherAssociado(@RequestBody AssociadoAtivoRequest corpo) {
        return SessaoResponse.de(
                contas.escolherAssociado(Cliente.atual().contaId(), corpo.associadoId(), corpo.refreshToken()));
    }

    @PostMapping(path = "/senha", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteAlterarSenha",
            summary = "Trocar a senha",
            security = @SecurityRequirement(name = "bearerCliente"),
            description = """
                    Troca a senha com a senha atual. Todas as outras sessões da conta são encerradas e uma sessão nova \
                    é devolvida. Senha de 10 a 128 caracteres.""")
    @ApiResponse(responseCode = "200", description = "Senha trocada; sessão nova")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (senhaAtual ou senha)")
    @ApiResponse(responseCode = "401", description = "TOKEN_INVALIDO")
    SessaoResponse alterarSenha(@RequestBody SenhaRequest corpo) {
        var cliente = Cliente.atual();
        return SessaoResponse.de(
                contas.alterarSenha(cliente.contaId(), cliente.associadoId(), corpo.senhaAtual(), corpo.novaSenha()));
    }

    @PostMapping(path = "/autocadastro", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteIniciarAutocadastro",
            summary = "Autocadastro: pedir código pelo CPF/CNPJ do associado",
            security = {},
            description = """
                    Primeiro passo do autocadastro. A pessoa informa o CPF/CNPJ do associado; o código vai SÓ para o \
                    e-mail já cadastrado no associado (ela nunca informa o destino). Pública.

                    A resposta é sempre 200 com a mesma mensagem e um destino mascarado, exista o cadastro ou não. \
                    Sem e-mail cadastrado, nada é enviado e o acesso só sai por convite da equipe. Limite: 5 por \
                    documento e 20 por IP a cada 15 minutos.""")
    @ApiResponse(responseCode = "200", description = "Pedido registrado (sem dizer se o associado existe)")
    @ApiResponse(responseCode = "429", description = "MUITAS_TENTATIVAS")
    CodigoResponse iniciarAutocadastro(@RequestBody AutocadastroRequest corpo, HttpServletRequest request) {
        return codigo(autocadastro.iniciar(corpo.documento(), Cliente.ip(request)));
    }

    @PostMapping(path = "/autocadastro/verificacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteVerificarAutocadastro",
            summary = "Autocadastro: conferir o código",
            security = {},
            description = """
                    Segundo passo: confere o código e devolve um token de cadastro de uso único, válido por 30 minutos, \
                    para concluir o cadastro. Pública. Até 3 tentativas por código.""")
    @ApiResponse(responseCode = "200", description = "Código conferido")
    @ApiResponse(responseCode = "401", description = "CODIGO_INVALIDO")
    @ApiResponse(responseCode = "429", description = "MUITAS_TENTATIVAS")
    TokenCadastroResponse verificarAutocadastro(@RequestBody VerificacaoRequest corpo, HttpServletRequest request) {
        var token = autocadastro.verificar(corpo.solicitacao(), corpo.codigo(), Cliente.ip(request));
        return new TokenCadastroResponse(token.token(), token.expiraEm());
    }

    @PostMapping(path = "/autocadastro/conclusao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteConcluirAutocadastro",
            summary = "Autocadastro: criar a conta e entrar",
            security = {},
            description = """
                    Último passo: nome, e-mail, CPF e senha da pessoa, com o aceite da versão vigente dos termos. \
                    Pública (o token de cadastro autoriza).

                    - Associado PF: o CPF precisa ser o do associado; a pessoa vira TITULAR.
                    - Associado PJ: a pessoa vira REPRESENTANTE e pode convidar membros.
                    - Quem já tem conta (mesmo CPF e e-mail) informa a senha dela e o acesso é juntado à conta.
                    - CPF de uma conta com e-mail de outra: 409 `CONTA_CONFLITANTE` (a equipe resolve).""")
    @ApiResponse(responseCode = "200", description = "Conta criada (ou juntada) e sessão aberta")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (nome, email, cpf ou senha)")
    @ApiResponse(responseCode = "401", description = "CADASTRO_EXPIRADO")
    @ApiResponse(responseCode = "409", description = "CONTA_CONFLITANTE ou TERMOS_DESATUALIZADOS")
    @ApiResponse(responseCode = "503", description = "TERMOS_NAO_PUBLICADOS")
    SessaoResponse concluirAutocadastro(@RequestBody ConclusaoCadastroRequest corpo, HttpServletRequest request) {
        return SessaoResponse.de(autocadastro.concluir(
                corpo.tokenCadastro(),
                corpo.nome(),
                corpo.email(),
                corpo.cpf(),
                corpo.senha(),
                corpo.termosVersao(),
                Cliente.ip(request)));
    }

    @PostMapping(path = "/convites/consulta", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteConsultarConvite",
            summary = "Ver o convite antes de aceitar",
            security = {},
            description = """
                    Mostra nome, e-mail, CPF mascarado e papel do convite, sem consumi-lo. Pública. O token vem no \
                    fragmento do link (após `#`), por isso vai no corpo e nunca na URL. Limite: 30 por IP a cada 15 \
                    minutos.""")
    @ApiResponse(responseCode = "200", description = "Convite válido")
    @ApiResponse(responseCode = "404", description = "CONVITE_INVALIDO")
    @ApiResponse(responseCode = "429", description = "MUITAS_TENTATIVAS")
    ConviteResponse consultarConvite(@RequestBody ConviteConsultaRequest corpo, HttpServletRequest request) {
        return convites.consultar(corpo.token(), Cliente.ip(request))
                .map(ClienteAuthController::convite)
                .orElseThrow(() ->
                        FalhaCliente.naoEncontrado("CONVITE_INVALIDO", "Convite inválido, expirado ou já usado."));
    }

    @PostMapping(path = "/convites/aceitacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "clienteAceitarConvite",
            summary = "Aceitar o convite e entrar",
            security = {},
            description = """
                    Cria a conta da pessoa convidada (com a senha e o aceite da versão vigente dos termos) e concede o \
                    acesso ao associado com o papel do convite. Quem já tem conta com o mesmo CPF e e-mail informa a \
                    senha dela. O convite vale uma vez. Pública.""")
    @ApiResponse(responseCode = "200", description = "Acesso concedido e sessão aberta")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (senha)")
    @ApiResponse(responseCode = "404", description = "CONVITE_INVALIDO")
    @ApiResponse(responseCode = "409", description = "CONTA_CONFLITANTE ou TERMOS_DESATUALIZADOS")
    @ApiResponse(responseCode = "503", description = "TERMOS_NAO_PUBLICADOS")
    SessaoResponse aceitarConvite(@RequestBody ConviteAceiteRequest corpo, HttpServletRequest request) {
        return SessaoResponse.de(
                convites.aceitar(corpo.token(), corpo.senha(), corpo.termosVersao(), Cliente.ip(request)));
    }

    static ConviteResponse convite(ConvitesCliente.Convite c) {
        return new ConviteResponse(
                c.id(), c.nome(), c.email(), c.cpfMascarado(), c.papel().name(), c.criadoEm(), c.expiraEm());
    }

    private static CodigoResponse codigo(ContasCliente.CodigoSolicitado s) {
        return new CodigoResponse(s.solicitacao(), s.meio(), s.destinoMascarado(), MENSAGEM_CODIGO);
    }
}

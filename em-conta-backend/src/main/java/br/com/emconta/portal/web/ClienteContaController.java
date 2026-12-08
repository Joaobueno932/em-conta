package br.com.emconta.portal.web;

import br.com.emconta.associados.ClienteAssociados.CampoAlteravel;
import br.com.emconta.portal.nucleo.AlteracoesCadastrais;
import br.com.emconta.portal.nucleo.ContasCliente;
import br.com.emconta.portal.nucleo.ConvitesCliente;
import br.com.emconta.portal.nucleo.FalhaCliente;
import br.com.emconta.portal.web.ClienteApi.AcessosResponse;
import br.com.emconta.portal.web.ClienteApi.AlteracaoCampoResponse;
import br.com.emconta.portal.web.ClienteApi.AlteracaoRequest;
import br.com.emconta.portal.web.ClienteApi.AlteracaoResponse;
import br.com.emconta.portal.web.ClienteApi.ConviteResponse;
import br.com.emconta.portal.web.ClienteApi.NovoConviteRequest;
import br.com.emconta.portal.web.ClienteApi.PessoaResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Pedidos de alteração cadastral e, para o representante do associado PJ, a gestão das pessoas com acesso. */
@RestController
@RequestMapping(path = "/api/v1/cliente", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Cliente: cadastro e acessos", description = "Pedido de alteração cadastral e pessoas com acesso")
@SecurityRequirement(name = "bearerCliente")
class ClienteContaController {

    private final AlteracoesCadastrais alteracoes;
    private final ConvitesCliente convites;
    private final ContasCliente contas;

    ClienteContaController(AlteracoesCadastrais alteracoes, ConvitesCliente convites, ContasCliente contas) {
        this.alteracoes = alteracoes;
        this.convites = convites;
        this.contas = contas;
    }

    @GetMapping("/alteracoes-cadastrais")
    @Operation(
            operationId = "clienteAlteracoesCadastrais",
            summary = "Pedidos de alteração cadastral",
            description = """
                    Pedidos de alteração do cadastro do associado ativo (até 100, do mais recente), com o valor atual e \
                    o pedido de cada campo e a situação: EM_ANALISE até a equipe resolver a pendência. """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "200", description = "Pedidos")
    List<AlteracaoResponse> listarAlteracoes() {
        Map<Long, String> nomes = new HashMap<>();
        return alteracoes.listar(Cliente.associado()).stream()
                .map(p -> alteracao(p, nomes))
                .toList();
    }

    @PostMapping(path = "/alteracoes-cadastrais", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "clientePedirAlteracaoCadastral",
            summary = "Pedir alteração cadastral",
            description = """
                    Pede a alteração de nome, nome fantasia, e-mail, telefone ou endereço do associado (RN-APP-06). \
                    Nada muda no cadastro: o pedido vira uma pendência CADASTRO para a equipe, com o valor atual e o \
                    pedido de cada campo, e fica na trilha da pessoa. Campos iguais aos do cadastro são ignorados; se \
                    nenhum mudar, 400. """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "201", description = "Pedido registrado")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (alteracoes ou observacao)")
    AlteracaoResponse pedirAlteracao(@RequestBody AlteracaoRequest corpo) {
        if (corpo.alteracoes() == null) {
            throw FalhaCliente.campoInvalido("alteracoes", "Informe pelo menos um campo a alterar.");
        }
        Map<CampoAlteravel, String> pedidos = new EnumMap<>(CampoAlteravel.class);
        corpo.alteracoes().forEach((campo, valor) -> {
            try {
                pedidos.put(CampoAlteravel.valueOf(campo), valor);
            } catch (IllegalArgumentException e) {
                throw FalhaCliente.campoInvalido("alteracoes", "Campo não pode ser alterado pelo app: " + campo + ".");
            }
        });
        var cliente = Cliente.atual();
        return alteracao(
                alteracoes.solicitar(cliente.contaId(), Cliente.associado(), pedidos, corpo.observacao()),
                new HashMap<>());
    }

    @GetMapping("/acessos")
    @Operation(
            operationId = "clienteAcessos",
            summary = "Pessoas com acesso ao associado",
            description = """
                    Pessoas com acesso ao associado ativo e convites pendentes. Só o REPRESENTANTE do associado PJ \
                    (os demais: 403 `SOMENTE_REPRESENTANTE`). """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "200", description = "Pessoas e convites")
    @ApiResponse(responseCode = "403", description = "SOMENTE_REPRESENTANTE ou TERMOS_PENDENTES")
    AcessosResponse acessos() {
        long associado = exigirRepresentante();
        return new AcessosResponse(
                convites.pessoas(associado).stream()
                        .map(p -> new PessoaResponse(
                                p.contaId(),
                                p.nome(),
                                p.email(),
                                p.cpfMascarado(),
                                p.papel().name(),
                                p.concedidoEm()))
                        .toList(),
                convites.pendentes(associado).stream()
                        .map(ClienteAuthController::convite)
                        .toList());
    }

    @PostMapping(path = "/acessos/convites", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "clienteConvidarPessoa",
            summary = "Convidar pessoa (representante)",
            description = """
                    O representante convida outra pessoa da empresa como MEMBRO: nome, e-mail e CPF próprios. O link \
                    vai para o e-mail informado, vale 7 dias e uma vez. Um convite novo para o mesmo e-mail cancela o \
                    anterior. """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "201", description = "Convite enviado")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (nome, email ou cpf)")
    @ApiResponse(responseCode = "403", description = "SOMENTE_REPRESENTANTE")
    ConviteResponse convidar(@RequestBody NovoConviteRequest corpo) {
        var cliente = Cliente.atual();
        return ClienteAuthController.convite(convites.convidarPeloRepresentante(
                cliente.contaId(), Cliente.associado(), corpo.nome(), corpo.email(), corpo.cpf()));
    }

    @PostMapping("/acessos/convites/{conviteId}/cancelamento")
    @Operation(
            operationId = "clienteCancelarConvite",
            summary = "Cancelar convite (representante)",
            description = "Cancela um convite ainda não usado do associado ativo. " + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "204", description = "Convite cancelado")
    @ApiResponse(responseCode = "403", description = "SOMENTE_REPRESENTANTE")
    @ApiResponse(responseCode = "404", description = "CONVITE_NAO_ENCONTRADO")
    ResponseEntity<Void> cancelarConvite(@PathVariable long conviteId) {
        convites.cancelarConvite(exigirRepresentante(), conviteId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/acessos/{contaId}/revogacao")
    @Operation(
            operationId = "clienteRevogarAcesso",
            summary = "Revogar acesso de um membro (representante)",
            description = """
                    Revoga o acesso de um MEMBRO ao associado ativo e encerra as sessões dele nesse associado. O acesso \
                    de titular e representantes só a equipe revoga (403 `REVOGACAO_RESERVADA`). """ + ClienteDadosController.PADRAO)
    @ApiResponse(responseCode = "204", description = "Acesso revogado")
    @ApiResponse(responseCode = "403", description = "SOMENTE_REPRESENTANTE ou REVOGACAO_RESERVADA")
    @ApiResponse(responseCode = "404", description = "ACESSO_NAO_ENCONTRADO")
    ResponseEntity<Void> revogar(@PathVariable long contaId) {
        var cliente = Cliente.atual();
        convites.revogarPeloRepresentante(cliente.contaId(), Cliente.associado(), contaId);
        return ResponseEntity.noContent().build();
    }

    private long exigirRepresentante() {
        var cliente = Cliente.atual();
        long associado = Cliente.associado();
        if (cliente.papel() != ContasCliente.Papel.REPRESENTANTE) {
            throw FalhaCliente.proibido(
                    "SOMENTE_REPRESENTANTE", "Só o representante do associado pode gerenciar os acessos.");
        }
        return associado;
    }

    private AlteracaoResponse alteracao(AlteracoesCadastrais.Pedido p, Map<Long, String> nomes) {
        return new AlteracaoResponse(
                p.id(),
                p.alteracoes().stream()
                        .map(a -> new AlteracaoCampoResponse(a.campo(), a.valorAtual(), a.valorPedido()))
                        .toList(),
                p.observacao(),
                p.situacao(),
                p.criadoEm(),
                nomes.computeIfAbsent(
                        p.contaId(),
                        id -> contas.conta(id).map(ContasCliente.Conta::nome).orElse("Cliente")));
    }
}

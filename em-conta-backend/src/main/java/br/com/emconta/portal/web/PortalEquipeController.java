package br.com.emconta.portal.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.portal.nucleo.AuditoriaCliente;
import br.com.emconta.portal.nucleo.ContasCliente.Papel;
import br.com.emconta.portal.nucleo.ConvitesCliente;
import br.com.emconta.portal.nucleo.FalhaCliente;
import br.com.emconta.portal.nucleo.TermosCliente;
import br.com.emconta.portal.web.ClienteApi.ConviteResponse;
import br.com.emconta.portal.web.ClienteApi.PessoaResponse;
import br.com.emconta.portal.web.ClienteApi.TermosResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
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

/**
 * Lado da equipe (API interna, sessão + CSRF) do portal do cliente: acessos e convites do associado, trilha da API do
 * cliente e publicação dos termos. Permissões na SecurityConfiguration: {@code portal:gerenciar-acessos} e
 * {@code portal:publicar-termos}, só do perfil ADMINISTRADOR.
 */
@RestController
@RequestMapping(path = "/api/v1/portal", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Portal do cliente (equipe)", description = "Convites, acessos, trilha e termos do app/portal do cliente")
class PortalEquipeController {

    private final ConvitesCliente convites;
    private final TermosCliente termos;
    private final AuditoriaCliente auditoria;
    private final Autoria autoria;

    PortalEquipeController(
            ConvitesCliente convites, TermosCliente termos, AuditoriaCliente auditoria, Autoria autoria) {
        this.convites = convites;
        this.termos = termos;
        this.auditoria = auditoria;
        this.autoria = autoria;
    }

    @Schema(name = "PortalAcessosAssociado")
    record AcessosResponse(
            @Schema(requiredMode = REQUIRED) List<PessoaResponse> pessoas,
            @Schema(requiredMode = REQUIRED) List<ConviteResponse> convitesPendentes) {}

    @Schema(name = "PortalNovoConviteRequest")
    record NovoConviteRequest(
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String email,

            @Schema(requiredMode = REQUIRED, description = "CPF da pessoa (no PF, o do próprio associado)")
            String cpf,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"TITULAR", "REPRESENTANTE", "MEMBRO"})
            String papel) {}

    @Schema(name = "PortalConviteCriado")
    record ConviteCriadoResponse(
            @Schema(requiredMode = REQUIRED) ConviteResponse convite,

            @Schema(requiredMode = REQUIRED, description = "O e-mail com o link saiu (falso: SMTP indisponível)")
            boolean emailEnviado) {}

    @Schema(name = "PortalRegistroTrilha")
    record TrilhaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            Long contaId,

            @Schema(requiredMode = REQUIRED, example = "BOLETO_BAIXADO")
            String acao,

            String referencia,
            String detalhe,
            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "PortalPublicarTermosRequest")
    record PublicarTermosRequest(
            @Schema(requiredMode = REQUIRED, description = "Texto completo (termos de uso e política de privacidade)")
            String texto) {}

    @GetMapping("/associados/{associadoId}/acessos")
    @Operation(
            operationId = "portalAcessosAssociado",
            summary = "Pessoas com acesso e convites do associado (portal:gerenciar-acessos)",
            description = """
                    Pessoas (contas do app/portal) com acesso ativo ao associado, com papel e data, e os convites ainda \
                    não usados. Permissão `portal:gerenciar-acessos`.""")
    @ApiResponse(responseCode = "200", description = "Pessoas e convites")
    @ApiResponse(responseCode = "401", description = "NAO_AUTENTICADO")
    @ApiResponse(responseCode = "403", description = "ACESSO_NEGADO")
    AcessosResponse acessos(@PathVariable long associadoId) {
        return new AcessosResponse(
                convites.pessoas(associadoId).stream()
                        .map(p -> new PessoaResponse(
                                p.contaId(),
                                p.nome(),
                                p.email(),
                                p.cpfMascarado(),
                                p.papel().name(),
                                p.concedidoEm()))
                        .toList(),
                convites.pendentes(associadoId).stream()
                        .map(ClienteAuthController::convite)
                        .toList());
    }

    @PostMapping(path = "/associados/{associadoId}/convites", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "portalConvidar",
            summary = "Convidar pessoa para o app/portal (portal:gerenciar-acessos)",
            description = """
                    Convida uma pessoa a acessar o associado pelo app/portal. PF: só TITULAR, com o CPF do associado. \
                    PJ: REPRESENTANTE (convida e revoga membros) ou MEMBRO. O link vai para o e-mail da pessoa, vale 7 \
                    dias e uma vez; um convite novo para o mesmo e-mail cancela o anterior. Permissão \
                    `portal:gerenciar-acessos`.""")
    @ApiResponse(responseCode = "201", description = "Convite criado")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (nome, email, cpf ou papel)")
    @ApiResponse(responseCode = "403", description = "ACESSO_NEGADO ou CSRF_INVALIDO")
    @ApiResponse(responseCode = "404", description = "ASSOCIADO_NAO_ENCONTRADO")
    ConviteCriadoResponse convidar(@PathVariable long associadoId, @RequestBody NovoConviteRequest corpo) {
        Papel papel;
        try {
            papel = Papel.valueOf(corpo.papel() == null ? "" : corpo.papel());
        } catch (IllegalArgumentException e) {
            throw FalhaCliente.campoInvalido("papel", "Papel inválido: use TITULAR, REPRESENTANTE ou MEMBRO.");
        }
        var convite = convites.convidarPelaEquipe(
                autoria.usuarioAtual(), associadoId, corpo.nome(), corpo.email(), corpo.cpf(), papel);
        return new ConviteCriadoResponse(ClienteAuthController.convite(convite), convite.enviado());
    }

    @PostMapping("/associados/{associadoId}/convites/{conviteId}/cancelamento")
    @Operation(
            operationId = "portalCancelarConvite",
            summary = "Cancelar convite (portal:gerenciar-acessos)",
            description = "Cancela um convite ainda não usado. Permissão `portal:gerenciar-acessos`.")
    @ApiResponse(responseCode = "204", description = "Convite cancelado")
    @ApiResponse(responseCode = "404", description = "CONVITE_NAO_ENCONTRADO")
    ResponseEntity<Void> cancelarConvite(@PathVariable long associadoId, @PathVariable long conviteId) {
        convites.cancelarConvite(associadoId, conviteId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/associados/{associadoId}/acessos/{contaId}/revogacao")
    @Operation(
            operationId = "portalRevogarAcesso",
            summary = "Revogar acesso de uma pessoa (portal:gerenciar-acessos)",
            description = """
                    Revoga o acesso da pessoa ao associado e encerra na hora as sessões dela nesse associado (o token de \
                    acesso é conferido no banco a cada requisição). Permissão `portal:gerenciar-acessos`.""")
    @ApiResponse(responseCode = "204", description = "Acesso revogado")
    @ApiResponse(responseCode = "404", description = "ACESSO_NAO_ENCONTRADO")
    ResponseEntity<Void> revogar(@PathVariable long associadoId, @PathVariable long contaId) {
        convites.revogarPelaEquipe(autoria.usuarioAtual(), associadoId, contaId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/associados/{associadoId}/trilha")
    @Operation(
            operationId = "portalTrilhaAssociado",
            summary = "Trilha da API do cliente no associado (portal:gerenciar-acessos)",
            description = """
                    O que as pessoas fizeram pelo app/portal neste associado (login, downloads, chamados, pedidos, \
                    convites), das 200 mais recentes. Sem senha, token, código ou documento completo. Permissão \
                    `portal:gerenciar-acessos`.""")
    @ApiResponse(responseCode = "200", description = "Trilha")
    List<TrilhaResponse> trilha(@PathVariable long associadoId) {
        return auditoria.doAssociado(associadoId, 200).stream()
                .map(r ->
                        new TrilhaResponse(r.id(), r.contaId(), r.acao(), r.referencia(), r.detalhe(), r.ocorridoEm()))
                .toList();
    }

    @GetMapping("/termos")
    @Operation(
            operationId = "portalTermosVigentes",
            summary = "Termos vigentes do app/portal (portal:publicar-termos)",
            description =
                    "Versão vigente dos termos; 404 enquanto nenhuma foi publicada. Permissão `portal:publicar-termos`.")
    @ApiResponse(responseCode = "200", description = "Termos")
    @ApiResponse(responseCode = "404", description = "TERMOS_NAO_PUBLICADOS")
    TermosResponse termos() {
        return termos.vigente()
                .map(t -> new TermosResponse(t.versao(), t.texto(), t.publicadaEm()))
                .orElseThrow(() -> FalhaCliente.naoEncontrado(
                        "TERMOS_NAO_PUBLICADOS", "Os termos de uso ainda não foram publicados."));
    }

    @PostMapping(path = "/termos", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "portalPublicarTermos",
            summary = "Publicar nova versão dos termos (portal:publicar-termos)",
            description = """
                    Publica uma versão nova dos termos de uso e da política de privacidade. A partir dela, todas as \
                    pessoas precisam aceitar de novo (as rotas de dados respondem `TERMOS_PENDENTES` até o aceite). \
                    Permissão `portal:publicar-termos`.""")
    @ApiResponse(responseCode = "201", description = "Versão publicada")
    @ApiResponse(responseCode = "400", description = "DADOS_INVALIDOS (texto)")
    TermosResponse publicar(@RequestBody PublicarTermosRequest corpo) {
        termos.publicar(autoria.usuarioAtual(), corpo.texto());
        return termos();
    }
}

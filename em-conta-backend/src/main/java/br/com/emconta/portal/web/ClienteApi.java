package br.com.emconta.portal.web;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import br.com.emconta.portal.nucleo.ContasCliente;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Contratos (DTOs) da API do cliente. Nomes de schema com prefixo "Cliente" para não colidir com os internos. */
final class ClienteApi {

    private ClienteApi() {}

    // ------------------------------------------------------------------ autenticação

    @Schema(name = "ClienteLoginRequest")
    record LoginRequest(
            @Schema(requiredMode = REQUIRED, description = "E-mail ou CPF da pessoa", example = "maria@exemplo.com")
            String login,

            @Schema(requiredMode = REQUIRED, example = "uma senha longa e só minha")
            String senha) {}

    @Schema(name = "ClienteCodigoRequest")
    record CodigoRequest(
            @Schema(requiredMode = REQUIRED, description = "E-mail ou CPF da pessoa")
            String login) {}

    @Schema(name = "ClienteCodigoSolicitado")
    record CodigoResponse(
            @Schema(requiredMode = REQUIRED, description = "Id da solicitação, usado na verificação do código")
            String solicitacao,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"EMAIL", "WHATSAPP"})
            String meio,

            @Schema(requiredMode = REQUIRED, example = "m***@e***.com")
            String destinoMascarado,

            @Schema(
                    requiredMode = REQUIRED,
                    example = "Se houver cadastro, enviamos um código para o contato registrado.")
            String mensagem) {}

    @Schema(name = "ClienteVerificacaoCodigoRequest")
    record VerificacaoRequest(
            @Schema(requiredMode = REQUIRED) String solicitacao,

            @Schema(requiredMode = REQUIRED, example = "123456")
            String codigo) {}

    @Schema(name = "ClienteRefreshRequest")
    record RefreshRequest(@Schema(requiredMode = REQUIRED) String refreshToken) {}

    @Schema(name = "ClienteAssociadoAtivoRequest")
    record AssociadoAtivoRequest(
            @Schema(requiredMode = REQUIRED) long associadoId,

            @Schema(requiredMode = REQUIRED, description = "Refresh token atual; é trocado por um novo")
            String refreshToken) {}

    @Schema(name = "ClienteSenhaRequest")
    record SenhaRequest(
            @Schema(requiredMode = REQUIRED) String senhaAtual,

            @Schema(requiredMode = REQUIRED, description = "10 a 128 caracteres")
            String novaSenha) {}

    @Schema(name = "ClienteAcessoAssociado")
    record AcessoAssociadoResponse(
            @Schema(requiredMode = REQUIRED) long associadoId,
            @Schema(requiredMode = REQUIRED) String nome,

            @Schema(requiredMode = REQUIRED, example = "12.***.***/0001-**")
            String documentoMascarado,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"TITULAR", "REPRESENTANTE", "MEMBRO"})
            String papel) {

        static AcessoAssociadoResponse de(ContasCliente.AcessoAssociado a) {
            return new AcessoAssociadoResponse(
                    a.associadoId(), a.nome(), a.documentoMascarado(), a.papel().name());
        }
    }

    @Schema(name = "ClienteSessao", description = "Tokens da sessão. Guarde o refresh token em armazenamento seguro.")
    record SessaoResponse(
            @Schema(requiredMode = REQUIRED, description = "JWT de acesso, curto; vai em Authorization: Bearer")
            String tokenAcesso,

            @Schema(requiredMode = REQUIRED) Instant acessoExpiraEm,

            @Schema(requiredMode = REQUIRED, description = "Opaco, rotativo: cada renovação devolve outro")
            String refreshToken,

            @Schema(requiredMode = REQUIRED) Instant refreshExpiraEm,

            @Schema(description = "Associado ativo; vazio quando a pessoa tem vários e ainda não escolheu")
            Long associadoAtivo,

            @Schema(requiredMode = REQUIRED) List<AcessoAssociadoResponse> associados,

            @Schema(requiredMode = REQUIRED, description = "Termos vigentes ainda não aceitos (aceite antes de seguir)")
            boolean termosPendentes) {

        static SessaoResponse de(ContasCliente.Sessao s) {
            return new SessaoResponse(
                    s.tokenAcesso(),
                    s.acessoExpiraEm(),
                    s.refreshToken(),
                    s.refreshExpiraEm(),
                    s.associadoAtivo(),
                    s.associados().stream().map(AcessoAssociadoResponse::de).toList(),
                    s.termosPendentes());
        }
    }

    @Schema(name = "ClienteAutocadastroRequest")
    record AutocadastroRequest(
            @Schema(requiredMode = REQUIRED, description = "CPF ou CNPJ do associado", example = "12.345.678/0001-95")
            String documento) {}

    @Schema(name = "ClienteTokenCadastro")
    record TokenCadastroResponse(
            @Schema(requiredMode = REQUIRED, description = "Uso único; vale por pouco tempo")
            String tokenCadastro,

            @Schema(requiredMode = REQUIRED) Instant expiraEm) {}

    @Schema(name = "ClienteConclusaoCadastroRequest")
    record ConclusaoCadastroRequest(
            @Schema(requiredMode = REQUIRED) String tokenCadastro,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String email,
            @Schema(requiredMode = REQUIRED) String cpf,

            @Schema(requiredMode = REQUIRED, description = "Senha nova; se a pessoa já tem conta, a senha dela")
            String senha,

            @Schema(requiredMode = REQUIRED, description = "Versão vigente dos termos, lida e aceita")
            int termosVersao) {}

    @Schema(name = "ClienteConviteConsultaRequest")
    record ConviteConsultaRequest(
            @Schema(requiredMode = REQUIRED, description = "Token do link do convite")
            String token) {}

    @Schema(name = "ClienteConviteAceiteRequest")
    record ConviteAceiteRequest(
            @Schema(requiredMode = REQUIRED) String token,

            @Schema(requiredMode = REQUIRED, description = "Senha nova; se a pessoa já tem conta, a senha dela")
            String senha,

            @Schema(requiredMode = REQUIRED) int termosVersao) {}

    @Schema(name = "ClienteConvite")
    record ConviteResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String email,

            @Schema(requiredMode = REQUIRED, example = "***.456.789-**")
            String cpfMascarado,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"TITULAR", "REPRESENTANTE", "MEMBRO"})
            String papel,

            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) Instant expiraEm) {}

    // ------------------------------------------------------------------ termos

    @Schema(name = "ClienteTermos")
    record TermosResponse(
            @Schema(requiredMode = REQUIRED) int versao,
            @Schema(requiredMode = REQUIRED) String texto,
            @Schema(requiredMode = REQUIRED) Instant publicadaEm) {}

    @Schema(name = "ClienteAceiteTermosRequest")
    record AceiteTermosRequest(
            @Schema(requiredMode = REQUIRED) int versao) {}

    // ------------------------------------------------------------------ dados

    @Schema(name = "ClienteConta")
    record ContaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String email,

            @Schema(requiredMode = REQUIRED, example = "***.456.789-**")
            String cpfMascarado,

            Integer termosVersaoAceita,
            @Schema(requiredMode = REQUIRED) boolean termosPendentes) {}

    @Schema(name = "ClienteEndereco")
    record EnderecoResponse(
            String cep,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cidade,
            String uf) {}

    @Schema(name = "ClienteContato")
    record ContatoResponse(@Schema(requiredMode = REQUIRED) String nome, String email, String telefone) {}

    @Schema(name = "ClienteAssociado")
    record AssociadoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"PF", "PJ"})
            String tipo,

            @Schema(requiredMode = REQUIRED) String nome,
            String nomeFantasia,
            @Schema(requiredMode = REQUIRED) String documento,
            @Schema(requiredMode = REQUIRED) EnderecoResponse endereco,
            @Schema(requiredMode = REQUIRED) List<ContatoResponse> contatos,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"TITULAR", "REPRESENTANTE", "MEMBRO"})
            String papel) {}

    @Schema(name = "ClienteMeusDados")
    record MeusDadosResponse(
            @Schema(requiredMode = REQUIRED) ContaResponse conta,

            @Schema(description = "Associado ativo; vazio enquanto não escolhido")
            AssociadoResponse associado,

            @Schema(requiredMode = REQUIRED) List<AcessoAssociadoResponse> associados) {}

    @Schema(name = "ClienteUc")
    record UcResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "ENERGISA_MS")
            String concessionaria,

            @Schema(requiredMode = REQUIRED) String numero,
            String denominacao,
            String endereco) {}

    @Schema(name = "ClienteFatura", description = "Fatura da concessionária (versão vigente e conferida)")
    record FaturaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) long ucId,
            @Schema(requiredMode = REQUIRED) String ucNumero,

            @Schema(requiredMode = REQUIRED, example = "2026-10")
            String competencia,

            @Schema(requiredMode = REQUIRED) BigDecimal valorConta,
            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,
            BigDecimal consumoKwh,
            BigDecimal energiaCompensadaKwh,

            @Schema(requiredMode = REQUIRED, description = "Há PDF da concessionária (falso na inserção manual)")
            boolean pdfDisponivel) {}

    @Schema(name = "ClienteCobranca")
    record CobrancaResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(example = "COB-000123") String codigo,
            @Schema(requiredMode = REQUIRED) long ucId,
            @Schema(requiredMode = REQUIRED) String ucNumero,

            @Schema(requiredMode = REQUIRED, example = "2026-10")
            String competencia,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"AGUARDANDO", "VENCIDA", "PARCIAL", "PAGA", "RENEGOCIADA", "CANCELADA"},
                    description = "Situação financeira atualizada pela Solução 360")
            String situacao,

            @Schema(requiredMode = REQUIRED) BigDecimal valor,
            @Schema(requiredMode = REQUIRED) LocalDate vencimento,
            @Schema(requiredMode = REQUIRED) BigDecimal energiaKwh,

            @Schema(description = "Só enquanto a cobrança pode ser paga")
            String linhaDigitavel,

            @Schema(description = "Só enquanto a cobrança pode ser paga")
            String codigoBarras,

            @Schema(description = "Pix copia e cola; só enquanto a cobrança pode ser paga")
            String pixCopiaCola,

            @Schema(requiredMode = REQUIRED, description = "O PDF do boleto pode ser baixado")
            boolean boletoDisponivel,

            BigDecimal valorPago,
            LocalDate dataPagamento,

            @Schema(requiredMode = REQUIRED, description = "A fatura de origem ganhou segunda via depois da emissão")
            boolean faturaSubstituida,

            @Schema(requiredMode = REQUIRED) Instant disponibilizadaEm) {}

    @Schema(name = "ClienteContrato")
    record ContratoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ADESAO", "ADITIVO", "CANCELAMENTO"})
            String tipo,

            @Schema(requiredMode = REQUIRED) String modelo,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"AGUARDANDO", "PARCIAL", "ASSINADO", "RECUSADO", "CANCELADO"})
            String situacao,

            Instant enviadoEm,
            Instant concluidoEm,
            Instant canceladoEm,

            @Schema(requiredMode = REQUIRED, description = "Números das UCs do contrato")
            List<String> ucs) {}

    @Schema(name = "ClienteEventoContrato")
    record EventoContratoResponse(
            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ENVIADO", "ASSINADO", "RECUSADO", "CONCLUIDO", "CANCELADO"})
            String tipo,

            @Schema(requiredMode = REQUIRED) Instant ocorridoEm) {}

    @Schema(name = "ClienteContratoDetalhe")
    record ContratoDetalheResponse(
            @Schema(requiredMode = REQUIRED) ContratoResponse contrato,
            @Schema(requiredMode = REQUIRED) List<EventoContratoResponse> historico) {}

    @Schema(name = "ClienteDocumento")
    record DocumentoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "CONTRATO_SOCIAL")
            String tipo,

            String descricao,
            @Schema(requiredMode = REQUIRED) String nomeArquivo,

            @Schema(requiredMode = REQUIRED, example = "PDF")
            String formato,

            @Schema(requiredMode = REQUIRED) long tamanho,
            @Schema(requiredMode = REQUIRED) Instant enviadoEm) {}

    @Schema(name = "ClienteEnergiaCompetencia")
    record EnergiaResponse(
            @Schema(requiredMode = REQUIRED) long ucId,
            @Schema(requiredMode = REQUIRED) String ucNumero,

            @Schema(requiredMode = REQUIRED, example = "2026-10")
            String competencia,

            BigDecimal consumoKwh,

            @Schema(description = "Energia compensada (injetada) na fatura da concessionária")
            BigDecimal energiaCompensadaKwh,

            @Schema(requiredMode = REQUIRED, example = "FATURA_CONCESSIONARIA")
            String origem,

            @Schema(requiredMode = REQUIRED, description = "Quando o dado foi conferido")
            Instant atualizadoEm) {}

    @Schema(name = "ClienteEnergia")
    record EnergiaResumoResponse(
            @Schema(requiredMode = REQUIRED) List<EnergiaResponse> competencias,

            @Schema(
                    requiredMode = REQUIRED,
                    description = "Informações que dependem do módulo de geração, ainda não entregue (RN-APP-03)",
                    example = "[\"creditos\", \"saldo\", \"geracao\"]")
            List<String> pendentesModuloGeracao) {}

    // ------------------------------------------------------------------ chamados

    @Schema(name = "ClienteNovoChamadoRequest")
    record NovoChamadoRequest(
            @Schema(requiredMode = REQUIRED, description = "Descrição; 1 a 4096 caracteres")
            String texto) {}

    @Schema(name = "ClienteMensagemRequest")
    record MensagemRequest(@Schema(requiredMode = REQUIRED) String texto) {}

    @Schema(name = "ClienteChamado")
    record ChamadoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(requiredMode = REQUIRED, example = "ATD-000123")
            String protocolo,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"AGUARDANDO", "EM_ATENDIMENTO", "ENCERRADO"},
                    description = "AGUARDANDO: na fila da equipe")
            String situacao,

            @Schema(requiredMode = REQUIRED) Instant abertoEm,
            Instant encerradoEm,
            Instant ultimaMensagemEm,

            @Schema(description = "Início da primeira mensagem")
            String resumo,

            @Schema(description = "Nome de quem abriu") String abertoPor) {}

    @Schema(name = "ClienteAnexo")
    record AnexoResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"IMAGEM", "DOCUMENTO", "AUDIO", "VIDEO"})
            String categoria,

            String mime,
            String nome,
            Long tamanho) {}

    @Schema(name = "ClienteMensagem")
    record MensagemResponse(
            @Schema(requiredMode = REQUIRED) long id,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"ENTRADA", "SAIDA"},
                    description = "ENTRADA: do cliente")
            String direcao,

            @Schema(requiredMode = REQUIRED) String tipo,
            String texto,
            @Schema(requiredMode = REQUIRED) Instant criadaEm,

            @Schema(requiredMode = REQUIRED, description = "Nome da pessoa (cliente) ou \"Equipe Em Conta\"")
            String autor,

            AnexoResponse anexo) {}

    @Schema(name = "ClienteChamadoDetalhe")
    record ChamadoDetalheResponse(
            @Schema(requiredMode = REQUIRED) ChamadoResponse chamado,
            @Schema(requiredMode = REQUIRED) List<MensagemResponse> mensagens) {}

    // ------------------------------------------------------------------ alterações cadastrais

    @Schema(name = "ClienteAlteracaoCadastralRequest")
    record AlteracaoRequest(
            @Schema(
                    requiredMode = REQUIRED,
                    description = "Campo → valor pedido. Campos: NOME, NOME_FANTASIA, EMAIL, TELEFONE, ENDERECO_CEP,"
                            + " ENDERECO_LOGRADOURO, ENDERECO_NUMERO, ENDERECO_COMPLEMENTO, ENDERECO_BAIRRO,"
                            + " ENDERECO_CIDADE, ENDERECO_UF")
            java.util.Map<String, String> alteracoes,

            @Schema(description = "Até 500 caracteres") String observacao) {}

    @Schema(name = "ClienteAlteracaoCampo")
    record AlteracaoCampoResponse(
            @Schema(requiredMode = REQUIRED) String campo, String valorAtual, String valorPedido) {}

    @Schema(name = "ClienteAlteracaoCadastral")
    record AlteracaoResponse(
            @Schema(requiredMode = REQUIRED) long id,
            @Schema(requiredMode = REQUIRED) List<AlteracaoCampoResponse> alteracoes,
            String observacao,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"EM_ANALISE", "CONCLUIDO"})
            String situacao,

            @Schema(requiredMode = REQUIRED) Instant criadoEm,
            @Schema(requiredMode = REQUIRED) String solicitadoPor) {}

    // ------------------------------------------------------------------ acessos (representante)

    @Schema(name = "ClienteNovoConviteRequest")
    record NovoConviteRequest(
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String email,
            @Schema(requiredMode = REQUIRED) String cpf) {}

    @Schema(name = "ClientePessoaComAcesso")
    record PessoaResponse(
            @Schema(requiredMode = REQUIRED) long contaId,
            @Schema(requiredMode = REQUIRED) String nome,
            @Schema(requiredMode = REQUIRED) String email,
            @Schema(requiredMode = REQUIRED) String cpfMascarado,

            @Schema(
                    requiredMode = REQUIRED,
                    allowableValues = {"TITULAR", "REPRESENTANTE", "MEMBRO"})
            String papel,

            @Schema(requiredMode = REQUIRED) Instant concedidoEm) {}

    @Schema(name = "ClienteAcessos")
    record AcessosResponse(
            @Schema(requiredMode = REQUIRED) List<PessoaResponse> pessoas,
            @Schema(requiredMode = REQUIRED) List<ConviteResponse> convitesPendentes) {}
}

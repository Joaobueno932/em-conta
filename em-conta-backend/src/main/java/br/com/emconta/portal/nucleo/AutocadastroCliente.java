package br.com.emconta.portal.nucleo;

import br.com.emconta.associados.ClienteAssociados;
import br.com.emconta.portal.nucleo.ContasCliente.Papel;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Autocadastro do cliente (decisão de 07/12/2026), em três passos:
 *
 * <ol>
 *   <li>a pessoa informa o CPF/CNPJ do associado; o código vai SÓ para o contato já cadastrado nele (ela nunca
 *       digita o destino). A resposta é sempre a mesma, exista o documento ou não, com o destino mascarado
 *       (fictício e estável quando não há cadastro);
 *   <li>confere o código e recebe um token de cadastro de uso único;
 *   <li>informa nome, e-mail, CPF e senha e aceita os termos: a conta é criada (ou juntada à que já tem) com o
 *       papel TITULAR (PF, CPF igual ao do associado) ou REPRESENTANTE (PJ).
 * </ol>
 *
 * <p>Sem contato cadastrado (ou só com telefone, enquanto o WhatsApp não tem modelo de autenticação aprovado),
 * nada é enviado e o acesso só sai por convite. Mesmos limites do login.
 */
@Service
public class AutocadastroCliente {

    private final JdbcClient jdbc;
    private final ContasCliente contas;
    private final ClienteAssociados associados;
    private final LimitadorCliente limites;
    private final AuditoriaCliente auditoria;
    private final PortalProperties propriedades;
    private final Clock clock;

    AutocadastroCliente(
            JdbcClient jdbc,
            ContasCliente contas,
            ClienteAssociados associados,
            LimitadorCliente limites,
            AuditoriaCliente auditoria,
            PortalProperties propriedades,
            Clock clock) {
        this.jdbc = jdbc;
        this.contas = contas;
        this.associados = associados;
        this.limites = limites;
        this.auditoria = auditoria;
        this.propriedades = propriedades;
        this.clock = clock;
    }

    public record TokenCadastro(String token, Instant expiraEm) {}

    public ContasCliente.CodigoSolicitado iniciar(String documento, String ip) {
        limites.consumir(LimitadorCliente.Tipo.AUTOCADASTRO_IP, ip);
        String chave =
                documento == null ? "" : documento.replaceAll("[\\s./-]", "").toUpperCase(java.util.Locale.ROOT);
        limites.consumir(LimitadorCliente.Tipo.AUTOCADASTRO_DOCUMENTO, chave);
        String solicitacao = UUID.randomUUID().toString();
        Optional<Long> associado =
                chave.isEmpty() || chave.length() > 14 ? Optional.empty() : associados.idPorDocumento(chave);
        Optional<ClienteAssociados.ContatoCadastrado> contato = associado.flatMap(a -> associados.contatos(a).stream()
                .filter(c -> c.email() != null && !c.email().isBlank())
                .findFirst());
        if (contato.isEmpty()) {
            return new ContasCliente.CodigoSolicitado(
                    solicitacao, "EMAIL", contas.destinoFicticio("autocadastro:" + chave));
        }
        String codigo = Segredos.codigo();
        Instant agora = clock.instant();
        jdbc.sql("insert into cliente_codigo (solicitacao, finalidade, associado_id, codigo_hash, expira_em, criado_em)"
                        + " values (:s, 'AUTOCADASTRO', :a, :hash, :expira, :agora)")
                .param("s", solicitacao)
                .param("a", associado.get())
                .param("hash", Segredos.sha256(solicitacao + ":" + codigo))
                .param("expira", Timestamp.from(agora.plus(propriedades.codigoValidade())))
                .param("agora", Timestamp.from(agora))
                .update();
        contas.enviarEmail(contato.get().email(), contato.get().nome(), codigo, "criar seu acesso");
        auditoria.registrar(
                null,
                associado.get(),
                "AUTOCADASTRO_CODIGO_ENVIADO",
                null,
                Mascaras.email(contato.get().email()));
        return new ContasCliente.CodigoSolicitado(
                solicitacao, "EMAIL", Mascaras.email(contato.get().email()));
    }

    public TokenCadastro verificar(String solicitacao, String codigo, String ip) {
        limites.consumir(LimitadorCliente.Tipo.AUTOCADASTRO_IP, ip);
        long associado = contas.conferirCodigo(solicitacao, codigo, "AUTOCADASTRO")
                .map(l -> ((Number) l.get("associado_id")).longValue())
                .orElseThrow(ContasCliente::codigoInvalido);
        String token = Segredos.token();
        Instant agora = clock.instant();
        Instant expira = agora.plus(propriedades.cadastroValidade());
        String id = UUID.randomUUID().toString();
        jdbc.sql("insert into cliente_codigo (solicitacao, finalidade, associado_id, codigo_hash, expira_em, criado_em)"
                        + " values (:s, 'CADASTRO', :a, :hash, :expira, :agora)")
                .param("s", id)
                .param("a", associado)
                .param("hash", Segredos.sha256(id + ":" + token))
                .param("expira", Timestamp.from(expira))
                .param("agora", Timestamp.from(agora))
                .update();
        auditoria.registrar(null, associado, "AUTOCADASTRO_CODIGO_CONFERIDO", null, null);
        // O token devolvido carrega o id da solicitação: "<id>.<segredo>".
        return new TokenCadastro(id + "." + token, expira);
    }

    @Transactional
    public ContasCliente.Sessao concluir(
            String tokenCadastro,
            String nome,
            String email,
            String cpfInformado,
            String senha,
            int termosVersao,
            String ip) {
        limites.consumir(LimitadorCliente.Tipo.AUTOCADASTRO_IP, ip);
        if (tokenCadastro == null || tokenCadastro.indexOf('.') != 36) {
            throw cadastroInvalido();
        }
        String id = tokenCadastro.substring(0, 36);
        String segredo = tokenCadastro.substring(37);
        Map<String, Object> linha =
                contas.conferirCodigo(id, segredo, "CADASTRO").orElseThrow(AutocadastroCliente::cadastroInvalido);
        long associado = ((Number) linha.get("associado_id")).longValue();
        String[] tipoDoc = associados.tipoEDocumento(associado).orElseThrow(AutocadastroCliente::cadastroInvalido);
        String cpf = Cpf.digitos(cpfInformado);
        if (!Cpf.valido(cpf)) {
            throw FalhaCliente.campoInvalido("cpf", "Informe um CPF válido.");
        }
        String nomeLimpo = nome == null ? "" : nome.strip();
        if (nomeLimpo.isEmpty() || nomeLimpo.length() > 150) {
            throw FalhaCliente.campoInvalido("nome", "Informe seu nome (até 150 caracteres).");
        }
        if (!ContasCliente.normalizarEmail(email).matches("[^@\\s]{1,64}@[^@\\s]+\\.[^@\\s]+")) {
            throw FalhaCliente.campoInvalido("email", "Informe um e-mail válido.");
        }
        boolean pf = "PF".equals(tipoDoc[0]);
        if (pf && !cpf.equals(tipoDoc[1])) {
            throw FalhaCliente.campoInvalido("cpf", "Use o CPF do titular do cadastro.");
        }
        long conta = contas.criarOuConferirConta(nomeLimpo, email, cpf, senha, termosVersao, ip);
        contas.conceder(conta, associado, pf ? Papel.TITULAR : Papel.REPRESENTANTE, null, null);
        auditoria.registrar(conta, associado, "AUTOCADASTRO_CONCLUIDO", null, null);
        return contas.abrirSessao(conta, associado, UUID.randomUUID().toString());
    }

    private static FalhaCliente cadastroInvalido() {
        return FalhaCliente.naoAutenticado(
                "CADASTRO_EXPIRADO", "A confirmação do código expirou ou já foi usada. Comece de novo.");
    }
}

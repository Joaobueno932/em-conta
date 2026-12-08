package br.com.emconta.portal.nucleo;

import br.com.emconta.associados.ClienteAssociados;
import br.com.emconta.portal.nucleo.ContasCliente.Papel;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Convites de pessoas para acessar um associado e a gestão desses acessos.
 *
 * <ul>
 *   <li>Associado PF: um TITULAR, cujo CPF é o do próprio associado.
 *   <li>Associado PJ: o administrador convida REPRESENTANTES ou MEMBROS; o representante convida MEMBROS e revoga
 *       membros. Cada pessoa tem nome, e-mail e CPF próprios.
 * </ul>
 *
 * <p>O link vai para o e-mail da pessoa convidada, vale {@link PortalProperties#conviteValidade()} e uma vez só.
 * Um convite novo para o mesmo e-mail e associado cancela o anterior.
 */
@Service
public class ConvitesCliente {

    private final JdbcClient jdbc;
    private final ContasCliente contas;
    private final ClienteAssociados associados;
    private final AuditoriaCliente auditoria;
    private final LimitadorCliente limites;
    private final PortalProperties propriedades;
    private final List<EnvioCodigoCliente> envios;
    private final String urlPublicaInterna;
    private final Clock clock;

    ConvitesCliente(
            JdbcClient jdbc,
            ContasCliente contas,
            ClienteAssociados associados,
            AuditoriaCliente auditoria,
            LimitadorCliente limites,
            PortalProperties propriedades,
            List<EnvioCodigoCliente> envios,
            @Value("${emconta.acesso.url-publica:}") String urlPublicaInterna,
            Clock clock) {
        this.jdbc = jdbc;
        this.contas = contas;
        this.associados = associados;
        this.auditoria = auditoria;
        this.limites = limites;
        this.propriedades = propriedades;
        this.envios = envios;
        this.urlPublicaInterna = urlPublicaInterna;
        this.clock = clock;
    }

    public record Convite(
            long id,
            String nome,
            String email,
            String cpfMascarado,
            Papel papel,
            Instant criadoEm,
            Instant expiraEm,
            boolean enviado) {}

    public record PessoaComAcesso(
            long contaId, String nome, String email, String cpfMascarado, Papel papel, Instant concedidoEm) {}

    /** Convite feito por um usuário interno (administrador). */
    @Transactional
    public Convite convidarPelaEquipe(
            long usuario, long associado, String nome, String email, String cpf, Papel papel) {
        return convidar(associado, nome, email, cpf, papel, usuario, null);
    }

    /** Convite feito pelo representante do associado PJ: só para MEMBRO. */
    @Transactional
    public Convite convidarPeloRepresentante(long conta, long associado, String nome, String email, String cpf) {
        exigirRepresentante(conta, associado);
        Convite convite = convidar(associado, nome, email, cpf, Papel.MEMBRO, null, conta);
        auditoria.registrar(
                conta, associado, "CONVITE_ENVIADO", "convite " + convite.id(), Mascaras.email(convite.email()));
        return convite;
    }

    private Convite convidar(
            long associado, String nome, String email, String cpfInformado, Papel papel, Long usuario, Long conta) {
        String[] tipoDoc = associados
                .tipoEDocumento(associado)
                .orElseThrow(() -> FalhaCliente.naoEncontrado("ASSOCIADO_NAO_ENCONTRADO", "Associado não encontrado."));
        String nomeLimpo = nome == null ? "" : nome.strip();
        if (nomeLimpo.isEmpty() || nomeLimpo.length() > 150) {
            throw FalhaCliente.campoInvalido("nome", "Informe o nome da pessoa (até 150 caracteres).");
        }
        String emailNormal = ContasCliente.normalizarEmail(email);
        if (!emailNormal.matches("[^@\\s]{1,64}@[^@\\s]+\\.[^@\\s]+") || emailNormal.length() > 254) {
            throw FalhaCliente.campoInvalido("email", "Informe um e-mail válido.");
        }
        String cpf = Cpf.digitos(cpfInformado);
        if (!Cpf.valido(cpf)) {
            throw FalhaCliente.campoInvalido("cpf", "Informe um CPF válido.");
        }
        boolean pf = "PF".equals(tipoDoc[0]);
        if (pf && papel != Papel.TITULAR) {
            throw FalhaCliente.campoInvalido("papel", "Associado pessoa física tem só o titular.");
        }
        if (!pf && papel == Papel.TITULAR) {
            throw FalhaCliente.campoInvalido("papel", "Associado pessoa jurídica tem representantes e membros.");
        }
        if (pf && !cpf.equals(tipoDoc[1])) {
            throw FalhaCliente.campoInvalido("cpf", "O titular precisa ter o CPF do próprio associado.");
        }
        Instant agora = clock.instant();
        jdbc.sql("update cliente_convite set cancelado_em = :agora where associado_id = :a and email = :e"
                        + " and usado_em is null and cancelado_em is null")
                .param("agora", Timestamp.from(agora))
                .param("a", associado)
                .param("e", emailNormal)
                .update();
        String token = Segredos.token();
        Instant expira = agora.plus(propriedades.conviteValidade());
        jdbc.sql("insert into cliente_convite (associado_id, nome, email, cpf, papel, token_hash, expira_em, criado_em,"
                        + " criado_por_usuario, criado_por_conta) values (:a, :nome, :email, :cpf, :papel, :hash, :expira,"
                        + " :agora, :u, :c)")
                .param("a", associado)
                .param("nome", nomeLimpo)
                .param("email", emailNormal)
                .param("cpf", cpf)
                .param("papel", papel.name())
                .param("hash", Segredos.sha256(token))
                .param("expira", Timestamp.from(expira))
                .param("agora", Timestamp.from(agora))
                .param("u", usuario)
                .param("c", conta)
                .update();
        long id = jdbc.sql("select id from cliente_convite where token_hash = :h")
                .param("h", Segredos.sha256(token))
                .query(Long.class)
                .single();
        String nomeAssociado =
                associados.dados(associado).map(ClienteAssociados.Dados::nome).orElse("o associado");
        boolean enviado = envios.stream()
                .filter(e -> e.atende(EnvioCodigoCliente.Meio.EMAIL))
                .findFirst()
                .map(e -> e.enviarConvite(emailNormal, nomeLimpo, nomeAssociado, link(token)))
                .orElse(false);
        return new Convite(id, nomeLimpo, emailNormal, Mascaras.cpf(cpf), papel, agora, expira, enviado);
    }

    /**
     * Aceita o convite: cria a conta (com senha e aceite dos termos vigentes) ou, se a pessoa já tem conta com o
     * mesmo CPF e e-mail, confere a senha dela e junta o acesso. Abre a sessão.
     */
    @Transactional
    public ContasCliente.Sessao aceitar(String token, String senha, int termosVersao, String ip) {
        limites.consumir(LimitadorCliente.Tipo.CONVITE_IP, ip);
        Map<String, Object> convite = valido(token).orElseThrow(ConvitesCliente::conviteInvalido);
        long conta = contas.criarOuConferirConta(
                (String) convite.get("nome"),
                (String) convite.get("email"),
                (String) convite.get("cpf"),
                senha,
                termosVersao,
                ip);
        long associado = ((Number) convite.get("associado_id")).longValue();
        int usados = jdbc.sql("update cliente_convite set usado_em = :agora where id = :id and usado_em is null")
                .param("agora", Timestamp.from(clock.instant()))
                .param("id", convite.get("id"))
                .update();
        if (usados == 0) {
            throw conviteInvalido();
        }
        contas.conceder(
                conta,
                associado,
                Papel.valueOf((String) convite.get("papel")),
                convite.get("criado_por_usuario") == null
                        ? null
                        : ((Number) convite.get("criado_por_usuario")).longValue(),
                convite.get("criado_por_conta") == null
                        ? null
                        : ((Number) convite.get("criado_por_conta")).longValue());
        auditoria.registrar(conta, associado, "CONVITE_ACEITO", "convite " + convite.get("id"), null);
        return contas.abrirSessao(conta, associado, java.util.UUID.randomUUID().toString());
    }

    /** Dados do convite para a tela de aceite (sem consumir o token). */
    public Optional<Convite> consultar(String token, String ip) {
        limites.consumir(LimitadorCliente.Tipo.CONVITE_IP, ip);
        return valido(token).map(ConvitesCliente::convite);
    }

    private Optional<Map<String, Object>> valido(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return jdbc
                .sql("select id, associado_id, nome, email, cpf, papel, criado_em, expira_em, criado_por_usuario,"
                        + " criado_por_conta from cliente_convite where token_hash = :h and usado_em is null"
                        + " and cancelado_em is null and expira_em > :agora")
                .param("h", Segredos.sha256(token))
                .param("agora", Timestamp.from(clock.instant()))
                .query()
                .listOfRows()
                .stream()
                .findFirst();
    }

    // ------------------------------------------------------------------ gestão dos acessos do associado

    public List<PessoaComAcesso> pessoas(long associado) {
        return jdbc.sql("select c.id, c.nome, c.email, c.cpf, a.papel, a.concedido_em from cliente_acesso a"
                        + " join cliente_conta c on c.id = a.conta_id where a.associado_id = :a and a.revogado_em is null"
                        + " order by a.concedido_em, a.id")
                .param("a", associado)
                .query((rs, n) -> new PessoaComAcesso(
                        rs.getLong(1),
                        rs.getString(2),
                        rs.getString(3),
                        Mascaras.cpf(rs.getString(4)),
                        Papel.valueOf(rs.getString(5)),
                        rs.getTimestamp(6).toInstant()))
                .list();
    }

    public List<Convite> pendentes(long associado) {
        return jdbc
                .sql("select id, associado_id, nome, email, cpf, papel, criado_em, expira_em from cliente_convite"
                        + " where associado_id = :a and usado_em is null and cancelado_em is null and expira_em > :agora"
                        + " order by criado_em desc")
                .param("a", associado)
                .param("agora", Timestamp.from(clock.instant()))
                .query()
                .listOfRows()
                .stream()
                .map(ConvitesCliente::convite)
                .toList();
    }

    @Transactional
    public void cancelarConvite(long associado, long convite) {
        int alterados = jdbc.sql("update cliente_convite set cancelado_em = :agora where id = :id and associado_id = :a"
                        + " and usado_em is null and cancelado_em is null")
                .param("agora", Timestamp.from(clock.instant()))
                .param("id", convite)
                .param("a", associado)
                .update();
        if (alterados == 0) {
            throw FalhaCliente.naoEncontrado("CONVITE_NAO_ENCONTRADO", "Convite não encontrado ou já usado.");
        }
    }

    /** Revogação pela equipe: qualquer pessoa do associado. */
    @Transactional
    public void revogarPelaEquipe(long usuario, long associado, long conta) {
        if (!contas.revogar(conta, associado, usuario, null)) {
            throw FalhaCliente.naoEncontrado("ACESSO_NAO_ENCONTRADO", "Acesso não encontrado.");
        }
    }

    /** Revogação pelo representante: só membros (titular e representantes ficam com a equipe). */
    @Transactional
    public void revogarPeloRepresentante(long representante, long associado, long conta) {
        exigirRepresentante(representante, associado);
        Optional<Papel> papel = contas.papel(conta, associado);
        if (papel.isEmpty()) {
            throw FalhaCliente.naoEncontrado("ACESSO_NAO_ENCONTRADO", "Acesso não encontrado.");
        }
        if (papel.get() != Papel.MEMBRO) {
            throw FalhaCliente.proibido(
                    "REVOGACAO_RESERVADA", "Só a equipe do Em Conta pode revogar o acesso de um representante.");
        }
        contas.revogar(conta, associado, null, representante);
        auditoria.registrar(representante, associado, "ACESSO_REVOGADO_POR_REPRESENTANTE", "conta " + conta, null);
    }

    private void exigirRepresentante(long conta, long associado) {
        if (contas.papel(conta, associado).filter(p -> p == Papel.REPRESENTANTE).isEmpty()) {
            throw FalhaCliente.proibido(
                    "SOMENTE_REPRESENTANTE", "Só o representante do associado pode gerenciar os acessos.");
        }
    }

    private String link(String token) {
        String base =
                propriedades.urlPublica() == null || propriedades.urlPublica().isBlank()
                        ? urlPublicaInterna
                        : propriedades.urlPublica();
        return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + "/cliente/convite#token=" + token;
    }

    private static Convite convite(Map<String, Object> c) {
        return new Convite(
                ((Number) c.get("id")).longValue(),
                (String) c.get("nome"),
                (String) c.get("email"),
                Mascaras.cpf((String) c.get("cpf")),
                Papel.valueOf((String) c.get("papel")),
                Instantes.de(c.get("criado_em")),
                Instantes.de(c.get("expira_em")),
                true);
    }

    private static FalhaCliente conviteInvalido() {
        return FalhaCliente.naoEncontrado("CONVITE_INVALIDO", "Convite inválido, expirado ou já usado.");
    }
}

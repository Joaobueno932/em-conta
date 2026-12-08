package br.com.emconta.portal.nucleo;

import br.com.emconta.associados.CatalogoAssociados;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contas de pessoa da API do cliente, acesso aos associados, sessões (token de acesso + refresh rotativo) e a
 * conferência feita a cada requisição autenticada.
 *
 * <p>Login por e-mail ou CPF da pessoa, com senha ou com código de uso único enviado ao e-mail da conta. Erro de
 * login não diz se a pessoa existe. Com acesso a um só associado, ele já fica ativo; com vários, a pessoa escolhe
 * e recebe um token novo.
 *
 * <p>Refresh token: opaco, só o hash é guardado, válido por {@link PortalProperties#refreshValidade()} e trocado a
 * cada uso. Reapresentar um token já trocado revoga a família inteira (todas as renovações daquele login).
 */
@Service
public class ContasCliente {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ContasCliente.class);

    public static final int SENHA_MINIMO = 10;
    public static final int SENHA_MAXIMO = 128;

    /** Hash de referência para conferir senha de login inexistente no mesmo tempo de um existente. */
    private final String hashFicticio;

    private final JdbcClient jdbc;
    private final PasswordEncoder senhas;
    private final TokensJwt tokens;
    private final PortalProperties propriedades;
    private final LimitadorCliente limites;
    private final AuditoriaCliente auditoria;
    private final TermosCliente termos;
    private final CatalogoAssociados associados;
    private final List<EnvioCodigoCliente> envios;
    private final Clock clock;

    ContasCliente(
            JdbcClient jdbc,
            PasswordEncoder senhas,
            TokensJwt tokens,
            PortalProperties propriedades,
            LimitadorCliente limites,
            AuditoriaCliente auditoria,
            TermosCliente termos,
            CatalogoAssociados associados,
            List<EnvioCodigoCliente> envios,
            Clock clock) {
        this.jdbc = jdbc;
        this.senhas = senhas;
        this.tokens = tokens;
        this.propriedades = propriedades;
        this.limites = limites;
        this.auditoria = auditoria;
        this.termos = termos;
        this.associados = associados;
        this.envios = envios;
        this.clock = clock;
        this.hashFicticio = senhas.encode(UUID.randomUUID().toString());
    }

    public enum Papel {
        TITULAR,
        REPRESENTANTE,
        MEMBRO
    }

    public record Conta(long id, String nome, String email, String cpf, String situacao, Integer termosVersao) {}

    public record AcessoAssociado(long associadoId, String nome, String documentoMascarado, Papel papel) {}

    /** Resultado de login, renovação ou troca de associado. */
    public record Sessao(
            String tokenAcesso,
            Instant acessoExpiraEm,
            String refreshToken,
            Instant refreshExpiraEm,
            Long associadoAtivo,
            List<AcessoAssociado> associados,
            boolean termosPendentes) {}

    /** Pessoa autenticada numa requisição, já conferida no banco (conta ativa e acesso não revogado). */
    public record ClienteAtual(long contaId, Long associadoId, Papel papel, boolean termosPendentes) {}

    /** Pedido de código: o id da solicitação e o destino mascarado (o mesmo formato exista a pessoa ou não). */
    public record CodigoSolicitado(String solicitacao, String meio, String destinoMascarado) {}

    // ------------------------------------------------------------------ login

    public Sessao entrar(String login, String senha, String ip) {
        limites.consumir(LimitadorCliente.Tipo.LOGIN_IP, ip);
        String chave = normalizarLogin(login);
        limites.consumir(LimitadorCliente.Tipo.LOGIN_PESSOA, chave);
        Optional<Map<String, Object>> conta = porLogin(chave);
        String hash = conta.map(c -> (String) c.get("senha_hash")).orElse(null);
        boolean confere = senhas.matches(senhaLimitada(senha), hash == null ? hashFicticio : hash) && hash != null;
        if (conta.isEmpty() || !confere || !"ATIVA".equals(conta.get().get("situacao"))) {
            conta.ifPresent(c -> auditoria.registrar(id(c), null, "LOGIN_RECUSADO", null, "senha"));
            log.info("API do cliente: login recusado para {}", Mascaras.login(chave));
            throw FalhaCliente.naoAutenticado(
                    "CREDENCIAIS_INVALIDAS", "E-mail/CPF ou senha incorretos, ou acesso bloqueado.");
        }
        limites.limpar(LimitadorCliente.Tipo.LOGIN_PESSOA, chave);
        long contaId = id(conta.get());
        auditoria.registrar(contaId, null, "LOGIN", null, "senha");
        log.info("API do cliente: login aceito para {} (conta {})", Mascaras.login(chave), contaId);
        return abrirSessao(contaId, null, UUID.randomUUID().toString());
    }

    /** Envia um código ao e-mail da conta. A resposta não revela se a pessoa existe. */
    public CodigoSolicitado pedirCodigo(String login, String ip) {
        limites.consumir(LimitadorCliente.Tipo.LOGIN_IP, ip);
        String chave = normalizarLogin(login);
        limites.consumir(LimitadorCliente.Tipo.CODIGO_PESSOA, chave);
        String solicitacao = UUID.randomUUID().toString();
        Optional<Map<String, Object>> conta = porLogin(chave).filter(c -> "ATIVA".equals(c.get("situacao")));
        if (conta.isEmpty()) {
            return new CodigoSolicitado(solicitacao, "EMAIL", destinoFicticio("login:" + chave));
        }
        long contaId = id(conta.get());
        String email = (String) conta.get().get("email");
        String codigo = Segredos.codigo();
        jdbc.sql("insert into cliente_codigo (solicitacao, finalidade, conta_id, codigo_hash, expira_em, criado_em)"
                        + " values (:s, 'LOGIN', :conta, :hash, :expira, :agora)")
                .param("s", solicitacao)
                .param("conta", contaId)
                .param("hash", Segredos.sha256(solicitacao + ":" + codigo))
                .param("expira", Timestamp.from(clock.instant().plus(propriedades.codigoValidade())))
                .param("agora", Timestamp.from(clock.instant()))
                .update();
        enviarEmail(email, (String) conta.get().get("nome"), codigo, "entrar");
        auditoria.registrar(contaId, null, "CODIGO_LOGIN_ENVIADO", null, Mascaras.email(email));
        return new CodigoSolicitado(solicitacao, "EMAIL", Mascaras.email(email));
    }

    public Sessao entrarComCodigo(String solicitacao, String codigo, String ip) {
        limites.consumir(LimitadorCliente.Tipo.LOGIN_IP, ip);
        long contaId = conferirCodigo(solicitacao, codigo, "LOGIN")
                .map(linha -> ((Number) linha.get("conta_id")).longValue())
                .orElseThrow(ContasCliente::codigoInvalido);
        Map<String, Object> conta = porId(contaId).orElseThrow(ContasCliente::codigoInvalido);
        if (!"ATIVA".equals(conta.get("situacao"))) {
            throw codigoInvalido();
        }
        auditoria.registrar(contaId, null, "LOGIN", null, "código");
        return abrirSessao(contaId, null, UUID.randomUUID().toString());
    }

    /**
     * Confere o código da solicitação (uso único, validade e no máximo {@link PortalProperties#codigoTentativas()}
     * tentativas). Devolve a linha do código já marcado como usado.
     */
    @Transactional(noRollbackFor = FalhaCliente.class)
    public Optional<Map<String, Object>> conferirCodigo(String solicitacao, String codigo, String finalidade) {
        if (solicitacao == null || codigo == null || solicitacao.length() > 36 || codigo.length() > 100) {
            return Optional.empty();
        }
        Optional<Map<String, Object>> linha = jdbc
                .sql(
                        "select id, conta_id, associado_id, codigo_hash, tentativas,"
                                + " expira_em, usado_em from cliente_codigo where solicitacao = :s and finalidade = :f for update")
                .param("s", solicitacao)
                .param("f", finalidade)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
        if (linha.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> c = linha.get();
        Instant agora = clock.instant();
        boolean valido = c.get("usado_em") == null
                && Instantes.de(c.get("expira_em")).isAfter(agora)
                && ((Number) c.get("tentativas")).intValue() < propriedades.codigoTentativas();
        if (!valido) {
            return Optional.empty();
        }
        if (!Segredos.iguais((String) c.get("codigo_hash"), Segredos.sha256(solicitacao + ":" + codigo.strip()))) {
            jdbc.sql("update cliente_codigo set tentativas = tentativas + 1 where id = :id")
                    .param("id", c.get("id"))
                    .update();
            return Optional.empty();
        }
        // Uso único mesmo com duas conferências simultâneas do mesmo código: só uma marca o uso.
        int marcados = jdbc.sql("update cliente_codigo set usado_em = :agora where id = :id and usado_em is null")
                .param("agora", Timestamp.from(agora))
                .param("id", c.get("id"))
                .update();
        return marcados == 1 ? Optional.of(c) : Optional.empty();
    }

    // ------------------------------------------------------------------ sessão

    /** Renova com rotação. Token já trocado: revoga a família (possível roubo) e recusa. */
    @Transactional(noRollbackFor = FalhaCliente.class)
    public Sessao renovar(String refresh) {
        Map<String, Object> linha = refresh(refresh).orElseThrow(ContasCliente::refreshInvalido);
        String familia = (String) linha.get("familia");
        long contaId = ((Number) linha.get("conta_id")).longValue();
        Instant agora = clock.instant();
        if (linha.get("trocado_em") != null) {
            revogarFamilia(familia);
            auditoria.registrar(contaId, null, "REFRESH_REUTILIZADO", null, "sessão revogada");
            throw refreshInvalido();
        }
        if (linha.get("revogado_em") != null
                || !Instantes.de(linha.get("expira_em")).isAfter(agora)) {
            throw refreshInvalido();
        }
        Long associado = linha.get("associado_id") == null ? null : ((Number) linha.get("associado_id")).longValue();
        boolean contaAtiva =
                porId(contaId).map(c -> "ATIVA".equals(c.get("situacao"))).orElse(false);
        if (!contaAtiva || (associado != null && papel(contaId, associado).isEmpty())) {
            revogarFamilia(familia);
            throw refreshInvalido();
        }
        jdbc.sql("update cliente_refresh set trocado_em = :agora where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("id", linha.get("id"))
                .update();
        return abrirSessao(contaId, associado, familia);
    }

    /** Encerra o login do refresh (a família inteira). Idempotente; token desconhecido não é erro. */
    public void sair(String refresh) {
        refresh(refresh).ifPresent(linha -> {
            revogarFamilia((String) linha.get("familia"));
            auditoria.registrar(((Number) linha.get("conta_id")).longValue(), null, "LOGOUT", null, null);
        });
    }

    /** Troca o associado ativo: o refresh atual é consumido e a mesma família segue com o novo associado. */
    @Transactional(noRollbackFor = FalhaCliente.class)
    public Sessao escolherAssociado(long contaId, long associado, String refresh) {
        Map<String, Object> linha = refresh(refresh)
                .filter(l -> ((Number) l.get("conta_id")).longValue() == contaId)
                .filter(l -> l.get("trocado_em") == null && l.get("revogado_em") == null)
                .orElseThrow(ContasCliente::refreshInvalido);
        if (papel(contaId, associado).isEmpty()) {
            throw FalhaCliente.naoEncontrado(
                    "ASSOCIADO_NAO_ENCONTRADO", "Associado não encontrado entre os seus acessos.");
        }
        jdbc.sql("update cliente_refresh set trocado_em = :agora where id = :id")
                .param("agora", Timestamp.from(clock.instant()))
                .param("id", linha.get("id"))
                .update();
        auditoria.registrar(contaId, associado, "ASSOCIADO_ESCOLHIDO", null, null);
        return abrirSessao(contaId, associado, (String) linha.get("familia"));
    }

    /** Troca a senha com a atual; todas as outras sessões da conta são encerradas. */
    @Transactional
    public Sessao alterarSenha(long contaId, Long associado, String atual, String nova) {
        Map<String, Object> conta = porId(contaId).orElseThrow(ContasCliente::refreshInvalido);
        String hash = (String) conta.get("senha_hash");
        if (hash == null || !senhas.matches(senhaLimitada(atual), hash)) {
            throw FalhaCliente.campoInvalido("senhaAtual", "A senha atual não confere.");
        }
        validarSenha(nova);
        jdbc.sql("update cliente_conta set senha_hash = :h, atualizada_em = :agora, versao = versao + 1 where id = :id")
                .param("h", senhas.encode(nova))
                .param("agora", Timestamp.from(clock.instant()))
                .param("id", contaId)
                .update();
        revogarDaConta(contaId, null);
        auditoria.registrar(contaId, associado, "SENHA_ALTERADA", null, null);
        return abrirSessao(contaId, associado, UUID.randomUUID().toString());
    }

    /**
     * Abre a sessão: com um só acesso, o associado já fica ativo. O associado pedido é mantido se o acesso ainda
     * vale; senão, a sessão segue sem associado até a pessoa escolher.
     */
    Sessao abrirSessao(long contaId, Long associadoPedido, String familia) {
        List<AcessoAssociado> acessos = acessos(contaId);
        Long associado = associadoPedido;
        if (associado != null && acessos.stream().noneMatch(a -> a.associadoId() == associadoPedido)) {
            associado = null;
        }
        if (associado == null && acessos.size() == 1) {
            associado = acessos.getFirst().associadoId();
        }
        Long ativo = associado;
        String papel = ativo == null
                ? null
                : acessos.stream()
                        .filter(a -> a.associadoId() == ativo)
                        .findFirst()
                        .orElseThrow()
                        .papel()
                        .name();
        TokensJwt.Emitido acesso = tokens.emitir(contaId, ativo, papel);
        String refresh = Segredos.token();
        Instant agora = clock.instant();
        Instant expira = agora.plus(propriedades.refreshValidade());
        jdbc.sql("insert into cliente_refresh (familia, conta_id, associado_id, token_hash, emitido_em, expira_em)"
                        + " values (:f, :conta, :associado, :hash, :agora, :expira)")
                .param("f", familia)
                .param("conta", contaId)
                .param("associado", ativo)
                .param("hash", Segredos.sha256(refresh))
                .param("agora", Timestamp.from(agora))
                .param("expira", Timestamp.from(expira))
                .update();
        log.info(
                "API do cliente: sessão aberta para a conta {} (acesso {}, refresh {})",
                contaId,
                Mascaras.token(acesso.token()),
                Mascaras.token(refresh));
        return new Sessao(acesso.token(), acesso.expiraEm(), refresh, expira, ativo, acessos, termosPendentes(contaId));
    }

    /** Conferência de cada requisição autenticada: conta ativa e, com associado, acesso ainda válido. */
    public Optional<ClienteAtual> conferir(TokensJwt.Conteudo token) {
        Optional<Map<String, Object>> conta = porId(token.contaId()).filter(c -> "ATIVA".equals(c.get("situacao")));
        if (conta.isEmpty()) {
            return Optional.empty();
        }
        Papel papel = null;
        if (token.associadoId() != null) {
            Optional<Papel> atual = papel(token.contaId(), token.associadoId());
            if (atual.isEmpty()) {
                return Optional.empty();
            }
            papel = atual.get();
        }
        Integer aceita = conta.get().get("termos_versao") == null
                ? null
                : ((Number) conta.get().get("termos_versao")).intValue();
        return Optional.of(new ClienteAtual(token.contaId(), token.associadoId(), papel, termos.pendente(aceita)));
    }

    // ------------------------------------------------------------------ consultas e apoio

    public List<AcessoAssociado> acessos(long contaId) {
        List<Object[]> linhas = jdbc.sql("select associado_id, papel from cliente_acesso where conta_id = :c"
                        + " and revogado_em is null order by concedido_em, id")
                .param("c", contaId)
                .query((rs, n) -> new Object[] {rs.getLong(1), rs.getString(2)})
                .list();
        var resumos = associados.porIds(linhas.stream().map(l -> (Long) l[0]).toList()).stream()
                .collect(java.util.stream.Collectors.toMap(CatalogoAssociados.ResumoAssociado::id, r -> r));
        return linhas.stream()
                .filter(l -> resumos.containsKey((Long) l[0]))
                .map(l -> {
                    var r = resumos.get((Long) l[0]);
                    return new AcessoAssociado(r.id(), r.nome(), r.documentoMascarado(), Papel.valueOf((String) l[1]));
                })
                .toList();
    }

    public Optional<Papel> papel(long contaId, long associado) {
        return jdbc.sql(
                        "select papel from cliente_acesso where conta_id = :c and associado_id = :a and revogado_em is null")
                .param("c", contaId)
                .param("a", associado)
                .query((rs, n) -> Papel.valueOf(rs.getString(1)))
                .optional();
    }

    public Optional<Conta> conta(long contaId) {
        return porId(contaId)
                .map(c -> new Conta(
                        id(c),
                        (String) c.get("nome"),
                        (String) c.get("email"),
                        (String) c.get("cpf"),
                        (String) c.get("situacao"),
                        c.get("termos_versao") == null ? null : ((Number) c.get("termos_versao")).intValue()));
    }

    boolean termosPendentes(long contaId) {
        return conta(contaId).map(c -> termos.pendente(c.termosVersao())).orElse(true);
    }

    /** Conta pelo CPF ou pelo e-mail (ambos únicos). */
    Optional<Map<String, Object>> porLogin(String chave) {
        if (chave.isEmpty()) {
            return Optional.empty();
        }
        return jdbc
                .sql(SELECT_CONTA + (chave.contains("@") ? " where email = :v" : " where cpf = :v"))
                .param("v", chave)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
    }

    Optional<Map<String, Object>> porId(long contaId) {
        return jdbc.sql(SELECT_CONTA + " where id = :id").param("id", contaId).query().listOfRows().stream()
                .findFirst();
    }

    /**
     * Cria a conta da pessoa ou, se ela já existe com o mesmo CPF e e-mail, confere a senha dela. Usado pelo
     * convite e pelo autocadastro. CPF de uma conta e e-mail de outra: conflito (a equipe resolve).
     */
    long criarOuConferirConta(String nome, String email, String cpf, String senha, int termosVersao, String ip) {
        String emailNormal = normalizarEmail(email);
        Optional<Map<String, Object>> porCpf = porLogin(cpf);
        Optional<Map<String, Object>> porEmail = porLogin(emailNormal);
        if (porCpf.isPresent() || porEmail.isPresent()) {
            if (porCpf.isEmpty() || porEmail.isEmpty() || id(porCpf.get()) != id(porEmail.get())) {
                throw FalhaCliente.conflito(
                        "CONTA_CONFLITANTE",
                        "Este CPF ou e-mail já está em outra conta. Fale com a equipe do Em Conta para liberar o acesso.");
            }
            Map<String, Object> existente = porCpf.get();
            String hash = (String) existente.get("senha_hash");
            if (!"ATIVA".equals(existente.get("situacao"))
                    || hash == null
                    || !senhas.matches(senhaLimitada(senha), hash)) {
                throw FalhaCliente.campoInvalido(
                        "senha", "Você já tem uma conta no Em Conta: informe a senha dela para juntar este acesso.");
            }
            aceitarTermos(id(existente), termosVersao, ip);
            return id(existente);
        }
        validarSenha(senha);
        termos.exigirVigente(termosVersao);
        Instant agora = clock.instant();
        try {
            jdbc.sql(
                            "insert into cliente_conta (nome, email, cpf, senha_hash, situacao, termos_versao, termos_aceitos_em,"
                                    + " termos_ip, criada_em, atualizada_em) values (:nome, :email, :cpf, :hash, 'ATIVA', :tv, :agora,"
                                    + " :ip, :agora, :agora)")
                    .param("nome", nome.strip())
                    .param("email", emailNormal)
                    .param("cpf", cpf)
                    .param("hash", senhas.encode(senha))
                    .param("tv", termosVersao)
                    .param("agora", Timestamp.from(agora))
                    .param("ip", ip)
                    .update();
        } catch (DuplicateKeyException e) {
            throw FalhaCliente.conflito(
                    "CONTA_CONFLITANTE", "Este CPF ou e-mail acabou de ser cadastrado. Tente entrar com ele.");
        }
        long id = id(porLogin(cpf).orElseThrow());
        auditoria.registrar(id, null, "CONTA_CRIADA", null, null);
        auditoria.registrar(id, null, "TERMOS_ACEITOS", "versão " + termosVersao, null);
        return id;
    }

    /** Aceite dos termos vigentes (versão, data e IP), pedido no primeiro acesso e a cada nova versão. */
    public void aceitarTermos(long contaId, int versao, String ip) {
        termos.exigirVigente(versao);
        jdbc.sql("update cliente_conta set termos_versao = :v, termos_aceitos_em = :agora, termos_ip = :ip,"
                        + " atualizada_em = :agora where id = :id")
                .param("v", versao)
                .param("agora", Timestamp.from(clock.instant()))
                .param("ip", ip)
                .param("id", contaId)
                .update();
        auditoria.registrar(contaId, null, "TERMOS_ACEITOS", "versão " + versao, null);
    }

    /** Concede o acesso (idempotente: acesso ativo igual não muda). */
    void conceder(long contaId, long associado, Papel papel, Long usuario, Long contaConcedente) {
        if (papel(contaId, associado).isPresent()) {
            return;
        }
        jdbc.sql("insert into cliente_acesso (conta_id, associado_id, papel, concedido_em, concedido_por_usuario,"
                        + " concedido_por_conta) values (:c, :a, :p, :agora, :u, :cc)")
                .param("c", contaId)
                .param("a", associado)
                .param("p", papel.name())
                .param("agora", Timestamp.from(clock.instant()))
                .param("u", usuario)
                .param("cc", contaConcedente)
                .update();
        auditoria.registrar(contaId, associado, "ACESSO_CONCEDIDO", papel.name(), null);
    }

    /** Revoga o acesso ao associado e encerra as sessões da conta nele. @return se havia acesso ativo */
    boolean revogar(long contaId, long associado, Long usuario, Long contaRevogadora) {
        int alterados = jdbc.sql("update cliente_acesso set revogado_em = :agora, revogado_por_usuario = :u,"
                        + " revogado_por_conta = :cr where conta_id = :c and associado_id = :a and revogado_em is null")
                .param("agora", Timestamp.from(clock.instant()))
                .param("u", usuario)
                .param("cr", contaRevogadora)
                .param("c", contaId)
                .param("a", associado)
                .update();
        if (alterados > 0) {
            revogarDaConta(contaId, associado);
            auditoria.registrar(contaId, associado, "ACESSO_REVOGADO", null, null);
        }
        return alterados > 0;
    }

    /** Encerra as sessões da conta (de um associado, ou todas). */
    void revogarDaConta(long contaId, Long associado) {
        List<String> familias = jdbc.sql("select distinct familia from cliente_refresh where conta_id = :c"
                        + " and revogado_em is null" + (associado == null ? "" : " and associado_id = :a"))
                .param("c", contaId)
                .params(associado == null ? Map.of() : Map.of("a", associado))
                .query(String.class)
                .list();
        familias.forEach(this::revogarFamilia);
    }

    private void revogarFamilia(String familia) {
        jdbc.sql("update cliente_refresh set revogado_em = :agora where familia = :f and revogado_em is null")
                .param("agora", Timestamp.from(clock.instant()))
                .param("f", familia)
                .update();
    }

    private Optional<Map<String, Object>> refresh(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return jdbc
                .sql("select id, familia, conta_id, associado_id, expira_em, trocado_em, revogado_em"
                        + " from cliente_refresh where token_hash = :h for update")
                .param("h", Segredos.sha256(token))
                .query()
                .listOfRows()
                .stream()
                .findFirst();
    }

    void enviarEmail(String email, String nome, String codigo, String finalidade) {
        envios.stream()
                .filter(e -> e.atende(EnvioCodigoCliente.Meio.EMAIL))
                .findFirst()
                .ifPresent(e -> e.enviarCodigo(EnvioCodigoCliente.Meio.EMAIL, email, nome, codigo, finalidade));
    }

    /**
     * Destino mascarado plausível e estável para quem não existe: a resposta do pedido de código tem sempre o
     * mesmo formato, e repetir o pedido mostra o mesmo destino (não dá para comparar e descobrir quem existe).
     */
    String destinoFicticio(String semente) {
        String h = Segredos.sha256(propriedades.jwtChave() + ":" + semente);
        String[] dominios = {"gmail.com", "hotmail.com", "outlook.com", "yahoo.com.br", "uol.com.br"};
        char inicial = (char) ('a' + Integer.parseInt(h.substring(0, 2), 16) % 26);
        String dominio = dominios[Integer.parseInt(h.substring(2, 4), 16) % dominios.length];
        return Mascaras.email(inicial + "x@" + dominio);
    }

    public static String normalizarLogin(String login) {
        if (login == null) {
            return "";
        }
        String limpo = login.strip();
        if (limpo.length() > 254) {
            return "";
        }
        return limpo.contains("@") ? normalizarEmail(limpo) : Cpf.digitos(limpo);
    }

    static String normalizarEmail(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    static void validarSenha(String senha) {
        if (senha == null
                || senha.length() < SENHA_MINIMO
                || senha.length() > SENHA_MAXIMO
                || senha.getBytes(StandardCharsets.UTF_8).length > 512) {
            throw FalhaCliente.campoInvalido(
                    "senha", "Use uma senha de " + SENHA_MINIMO + " a " + SENHA_MAXIMO + " caracteres.");
        }
        if (senha.isBlank()) {
            throw FalhaCliente.campoInvalido("senha", "A senha não pode ser só espaços.");
        }
    }

    /** Senhas enormes não chegam ao Argon2 (custo): conferem como erradas. */
    private static String senhaLimitada(String senha) {
        return senha == null || senha.length() > SENHA_MAXIMO ? "" : senha;
    }

    private static long id(Map<String, Object> linha) {
        return ((Number) linha.get("id")).longValue();
    }

    static FalhaCliente codigoInvalido() {
        return FalhaCliente.naoAutenticado("CODIGO_INVALIDO", "Código inválido ou expirado. Peça um novo código.");
    }

    static FalhaCliente refreshInvalido() {
        return FalhaCliente.naoAutenticado("SESSAO_INVALIDA", "Sua sessão terminou. Entre novamente.");
    }

    private static final String SELECT_CONTA =
            "select id, nome, email, cpf, senha_hash, situacao, termos_versao from cliente_conta";
}

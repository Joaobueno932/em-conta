package br.com.emconta.portal;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Mailpit;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/**
 * API do cliente (M14) sobre MySQL e Mailpit reais: convite, termos, sessão com refresh rotativo, autocadastro sem
 * revelar quem é cliente, acesso cruzado entre associados (inclusive por id direto), chamados no atendimento,
 * pedido de alteração cadastral, separação da API interna e logs sem dados sensíveis.
 */
class ApiClienteIntegrationTests extends ApiIntegracao {

    private static final String C = "/api/v1/cliente";
    private static final String SENHA_CLIENTE = "senha do cliente 123";
    private static final AtomicInteger MES = new AtomicInteger();

    @Value("${mailpit.api}")
    String mailpitApi;

    private Navegador admin;
    private int termos;

    @BeforeEach
    void preparar() {
        jdbc.sql("update parametro_sistema set valor = 15 where chave = 'COBRANCA_DESCONTO_PERCENTUAL'")
                .update();
        jdbc.sql("update parametro_sistema set valor = 10 where chave = 'COBRANCA_DIA_VENCIMENTO'")
                .update();
        admin = administrador();
        termos = publicarTermos();
    }

    // ------------------------------------------------------------------ convite, termos e sessão

    @Test
    void conviteDaEquipeAbreSessaoComRefreshRotativoEReutilizacaoRevogaTudo() {
        long associado = associadoPj();
        String email = emailUnico("rep");
        String cpf = cpfValido();
        MockHttpServletResponse convite = admin.post(
                "/api/v1/portal/associados/" + associado + "/convites",
                Map.of("nome", "Rita Representante", "email", email, "cpf", cpf, "papel", "REPRESENTANTE"));
        assertThat(convite.getStatus()).isEqualTo(201);
        assertThat(corpo(convite).get("emailEnviado").asBoolean()).isTrue();
        String token = mailpit().aguardarToken(email, "/cliente/convite", 1);

        AppCliente app = new AppCliente(mvc, json);
        JsonNode visto = app.corpo(app.post(C + "/auth/convites/consulta", Map.of("token", token)));
        assertThat(visto.get("papel").asString()).isEqualTo("REPRESENTANTE");
        assertThat(visto.get("cpfMascarado").asString()).doesNotContain(cpf.substring(0, 3));

        // Termos de versão antiga: recusado sem consumir o convite.
        assertThat(codigo(app.post(
                        C + "/auth/convites/aceitacao",
                        Map.of("token", token, "senha", SENHA_CLIENTE, "termosVersao", termos - 1))))
                .isEqualTo("TERMOS_DESATUALIZADOS");
        JsonNode sessao = app.sessao(app.post(
                C + "/auth/convites/aceitacao",
                Map.of("token", token, "senha", SENHA_CLIENTE, "termosVersao", termos)));
        assertThat(sessao.get("associadoAtivo").asLong()).isEqualTo(associado);
        assertThat(sessao.get("termosPendentes").asBoolean()).isFalse();
        assertThat(sessao.at("/associados/0/papel").asString()).isEqualTo("REPRESENTANTE");
        // O convite vale uma vez.
        assertThat(codigo(new AppCliente(mvc, json)
                        .post(
                                C + "/auth/convites/aceitacao",
                                Map.of("token", token, "senha", SENHA_CLIENTE, "termosVersao", termos))))
                .isEqualTo("CONVITE_INVALIDO");

        JsonNode eu = app.corpo(app.get(C + "/eu"));
        assertThat(eu.at("/conta/email").asString()).isEqualTo(email);
        assertThat(eu.at("/associado/id").asLong()).isEqualTo(associado);

        // Login por CPF (com pontuação) e por e-mail.
        AppCliente outro = new AppCliente(mvc, json);
        outro.sessao(outro.post(C + "/auth/login", Map.of("login", formatarCpf(cpf), "senha", SENHA_CLIENTE)));
        assertThat(outro.get(C + "/ucs").getStatus()).isEqualTo(200);

        // Renovação rotativa: o refresh usado deixa de valer; reapresentá-lo revoga a família inteira.
        String primeiro = app.refreshToken;
        app.sessao(app.post(C + "/auth/refresh", Map.of("refreshToken", primeiro)));
        String segundo = app.refreshToken;
        assertThat(segundo).isNotEqualTo(primeiro);
        assertThat(codigo(app.post(C + "/auth/refresh", Map.of("refreshToken", primeiro))))
                .isEqualTo("SESSAO_INVALIDA");
        assertThat(codigo(app.post(C + "/auth/refresh", Map.of("refreshToken", segundo))))
                .isEqualTo("SESSAO_INVALIDA");
        // A outra sessão (outro login) continua valendo; sair a encerra.
        assertThat(outro.post(C + "/auth/logout", Map.of("refreshToken", outro.refreshToken))
                        .getStatus())
                .isEqualTo(204);
        assertThat(codigo(outro.post(C + "/auth/refresh", Map.of("refreshToken", outro.refreshToken))))
                .isEqualTo("SESSAO_INVALIDA");
    }

    @Test
    void termosSaoExigidosNoPrimeiroAcessoEAcadaNovaVersao() {
        long associado = associadoPj();
        AppCliente app = clienteNoAssociado(associado, "REPRESENTANTE", null);
        assertThat(app.get(C + "/ucs").getStatus()).isEqualTo(403);
        assertThat(codigo(app.get(C + "/ucs"))).isEqualTo("TERMOS_PENDENTES");
        // "Meus dados" e os termos funcionam com o aceite pendente.
        assertThat(app.corpo(app.get(C + "/eu")).at("/conta/termosPendentes").asBoolean())
                .isTrue();
        JsonNode vigente = app.corpo(app.get(C + "/termos"));
        assertThat(vigente.get("versao").asInt()).isEqualTo(termos);
        assertThat(app.post(C + "/termos/aceite", Map.of("versao", termos)).getStatus())
                .isEqualTo(204);
        assertThat(app.get(C + "/ucs").getStatus()).isEqualTo(200);

        int nova = publicarTermos();
        assertThat(codigo(app.get(C + "/ucs"))).isEqualTo("TERMOS_PENDENTES");
        assertThat(app.post(C + "/termos/aceite", Map.of("versao", nova)).getStatus())
                .isEqualTo(204);
        assertThat(app.get(C + "/ucs").getStatus()).isEqualTo(200);
        Map<String, Object> aceite = jdbc.sql("select termos_versao, termos_ip from cliente_conta c"
                        + " join cliente_acesso a on a.conta_id = c.id where a.associado_id = :a")
                .param("a", associado)
                .query()
                .singleRow();
        assertThat(((Number) aceite.get("termos_versao")).intValue()).isEqualTo(nova);
        assertThat(aceite.get("termos_ip")).isNotNull();
    }

    @Test
    void loginErradoNaoRevelaAPessoaEBloqueiaDepoisDoLimite() {
        long associado = associadoPj();
        String email = emailUnico("bloq");
        clienteNoAssociado(associado, "REPRESENTANTE", email);
        AppCliente app = new AppCliente(mvc, json);
        String inexistente = codigo(app.post(C + "/auth/login", Map.of("login", emailUnico("ninguem"), "senha", "x")));
        String errada = codigo(app.post(C + "/auth/login", Map.of("login", email, "senha", "senha errada 12345")));
        assertThat(inexistente).isEqualTo(errada).isEqualTo("CREDENCIAIS_INVALIDAS");
        for (int i = 0; i < 4; i++) {
            app.post(C + "/auth/login", Map.of("login", email, "senha", "senha errada 12345"));
        }
        MockHttpServletResponse bloqueado = app.post(C + "/auth/login", Map.of("login", email, "senha", SENHA_CLIENTE));
        assertThat(bloqueado.getStatus()).isEqualTo(429);
        assertThat(bloqueado.getHeader("Retry-After")).isNotBlank();
    }

    @Test
    void loginPorCodigoNoEmailDaConta() {
        long associado = associadoPj();
        String email = emailUnico("cod");
        clienteNoAssociado(associado, "REPRESENTANTE", email, true);
        AppCliente app = new AppCliente(mvc, json);
        JsonNode pedido = app.corpo(app.post(C + "/auth/codigo", Map.of("login", email)));
        assertThat(pedido.get("destinoMascarado").asString()).doesNotContain(email);
        String codigo = aguardarCodigo(email, 1);
        assertThat(codigo(app.post(
                        C + "/auth/codigo/verificacao",
                        Map.of(
                                "solicitacao",
                                pedido.get("solicitacao").asString(),
                                "codigo",
                                "000000".equals(codigo) ? "111111" : "000000"))))
                .isEqualTo("CODIGO_INVALIDO");
        app.sessao(app.post(
                C + "/auth/codigo/verificacao",
                Map.of("solicitacao", pedido.get("solicitacao").asString(), "codigo", codigo)));
        assertThat(app.get(C + "/ucs").getStatus()).isEqualTo(200);
        // Uso único.
        assertThat(codigo(new AppCliente(mvc, json)
                        .post(
                                C + "/auth/codigo/verificacao",
                                Map.of("solicitacao", pedido.get("solicitacao").asString(), "codigo", codigo))))
                .isEqualTo("CODIGO_INVALIDO");
    }

    // ------------------------------------------------------------------ autocadastro

    @Test
    void autocadastroEnviaCodigoSoAoContatoCadastradoSemRevelarQuemECliente() {
        String cpf = cpfValido();
        long associado = corpo(admin.post(
                        "/api/v1/associados",
                        Map.of("tipo", "PF", "documento", cpf, "nome", "Paula " + UUID.randomUUID())))
                .get("id")
                .asLong();
        String contato = emailUnico("contato");
        assertThat(admin.post(
                                "/api/v1/associados/" + associado + "/contatos",
                                Map.of("nome", "Paula", "email", contato))
                        .getStatus())
                .isEqualTo(201);

        AppCliente app = new AppCliente(mvc, json);
        JsonNode existe = app.corpo(app.post(C + "/auth/autocadastro", Map.of("documento", formatarCpf(cpf))));
        JsonNode naoExiste = app.corpo(app.post(C + "/auth/autocadastro", Map.of("documento", cpfValido())));
        // Mesma forma e mesma mensagem; o destino aparece mascarado nos dois.
        assertThat(existe.properties().stream().map(Map.Entry::getKey).toList())
                .isEqualTo(
                        naoExiste.properties().stream().map(Map.Entry::getKey).toList());
        assertThat(existe.get("mensagem").asString())
                .isEqualTo(naoExiste.get("mensagem").asString());
        assertThat(existe.get("destinoMascarado").asString()).contains("***").doesNotContain(contato);
        assertThat(naoExiste.get("destinoMascarado").asString()).contains("***");

        String codigo = aguardarCodigo(contato, 1);
        JsonNode cadastro = app.corpo(app.post(
                C + "/auth/autocadastro/verificacao",
                Map.of("solicitacao", existe.get("solicitacao").asString(), "codigo", codigo)));
        String tokenCadastro = cadastro.get("tokenCadastro").asString();
        // PF: o CPF da conta precisa ser o do titular.
        Map<String, Object> pedido = new HashMap<>(Map.of(
                "tokenCadastro",
                tokenCadastro,
                "nome",
                "Paula Titular",
                "email",
                emailUnico("paula"),
                "cpf",
                cpfValido(),
                "senha",
                SENHA_CLIENTE,
                "termosVersao",
                termos));
        assertThat(codigo(app.post(C + "/auth/autocadastro/conclusao", pedido))).isEqualTo("DADOS_INVALIDOS");
        pedido.put("cpf", cpf);
        JsonNode sessao = app.sessao(app.post(C + "/auth/autocadastro/conclusao", pedido));
        assertThat(sessao.get("associadoAtivo").asLong()).isEqualTo(associado);
        assertThat(sessao.at("/associados/0/papel").asString()).isEqualTo("TITULAR");
        assertThat(app.get(C + "/ucs").getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ acesso cruzado

    @Test
    void clienteDeUmAssociadoNaoVeNadaDeOutroNemPorIdDireto() {
        Cenario a = cenario();
        Cenario b = cenario();
        AppCliente clienteA = clienteNoAssociado(a.associado(), "REPRESENTANTE", null, true);
        AppCliente clienteB = clienteNoAssociado(b.associado(), "REPRESENTANTE", null, true);

        // Cada um vê o que é seu.
        assertThat(ids(clienteA.get(C + "/ucs"))).containsExactly(a.uc());
        assertThat(ids(clienteA.get(C + "/faturas"))).containsExactly(a.fatura());
        assertThat(ids(clienteA.get(C + "/cobrancas"))).containsExactly(a.cobranca());
        assertThat(ids(clienteA.get(C + "/contratos"))).containsExactly(a.contrato());
        assertThat(ids(clienteA.get(C + "/documentos"))).containsExactly(a.documento());
        long chamadoB = clienteB.corpo(clienteB.post(C + "/chamados", Map.of("texto", "Dúvida da empresa B")))
                .at("/chamado/id")
                .asLong();
        assertThat(ids(clienteA.get(C + "/chamados"))).doesNotContain(chamadoB);

        // Nada de B, nem por id direto: 404 como se não existisse.
        List<String> rotasDeB = List.of(
                C + "/ucs/" + b.uc(),
                C + "/faturas/" + b.fatura() + "/pdf",
                C + "/cobrancas/" + b.cobranca(),
                C + "/cobrancas/" + b.cobranca() + "/boleto",
                C + "/contratos/" + b.contrato(),
                C + "/contratos/" + b.contrato() + "/documento",
                C + "/documentos/" + b.documento() + "/arquivo",
                C + "/chamados/" + chamadoB,
                C + "/chamados/" + chamadoB + "/anexos/1");
        for (String rota : rotasDeB) {
            assertThat(clienteA.get(rota).getStatus()).as(rota).isEqualTo(404);
        }
        assertThat(clienteA.post(C + "/chamados/" + chamadoB + "/mensagens", Map.of("texto", "intrometido"))
                        .getStatus())
                .isEqualTo(404);
        assertThat(clienteA.multipart(
                                C + "/chamados/" + chamadoB + "/anexos",
                                new MockMultipartFile("arquivo", "a.png", "image/png", new byte[] {1}))
                        .getStatus())
                .isIn(400, 404);
        // Escolher como ativo um associado sem acesso: 404, sem token novo.
        assertThat(codigo(clienteA.post(
                        C + "/auth/associado-ativo",
                        Map.of("associadoId", b.associado(), "refreshToken", clienteA.refreshToken))))
                .isEqualTo("ASSOCIADO_NAO_ENCONTRADO");
        // Revogado pela equipe: o token ainda dentro da validade deixa de valer na hora.
        long contaA = jdbc.sql("select conta_id from cliente_acesso where associado_id = :a")
                .param("a", a.associado())
                .query(Long.class)
                .single();
        assertThat(admin.post("/api/v1/portal/associados/" + a.associado() + "/acessos/" + contaA + "/revogacao", null)
                        .getStatus())
                .isEqualTo(204);
        assertThat(codigo(clienteA.get(C + "/ucs"))).isEqualTo("TOKEN_INVALIDO");
        assertThat(codigo(clienteA.post(C + "/auth/refresh", Map.of("refreshToken", clienteA.refreshToken))))
                .isEqualTo("SESSAO_INVALIDA");
    }

    @Test
    void cobrancasSoDisponibilizadasESemProcessandoFalhaOuEmissaoIncerta() {
        Cenario c = cenario();
        AppCliente app = clienteNoAssociado(c.associado(), "REPRESENTANTE", null, true);
        JsonNode cobranca = app.corpo(app.get(C + "/cobrancas/" + c.cobranca()));
        assertThat(cobranca.get("situacao").asString()).isEqualTo("AGUARDANDO");
        assertThat(cobranca.get("linhaDigitavel").isNull()).isFalse();
        assertThat(cobranca.get("pixCopiaCola").isNull()).isFalse();
        assertThat(app.get(C + "/cobrancas/" + c.cobranca() + "/boleto").getStatus())
                .isEqualTo(200);

        for (String estado : List.of(
                "situacao = 'PROCESSANDO'",
                "situacao = 'FALHA'",
                "emissao_incerta = true",
                "disponibilizada_em = null")) {
            jdbc.sql("update cobranca set " + estado + " where id = :id")
                    .param("id", c.cobranca())
                    .update();
            assertThat(ids(app.get(C + "/cobrancas"))).as(estado).isEmpty();
            assertThat(app.get(C + "/cobrancas/" + c.cobranca()).getStatus())
                    .as(estado)
                    .isEqualTo(404);
            jdbc.sql("update cobranca set situacao = 'AGUARDANDO', emissao_incerta = false,"
                            + " disponibilizada_em = coalesce(disponibilizada_em, :agora) where id = :id")
                    .param("agora", Timestamp.from(Instant.now()))
                    .param("id", c.cobranca())
                    .update();
        }
        // Paga: continua visível, sem meios de pagamento.
        jdbc.sql("update cobranca set situacao = 'PAGA' where id = :id")
                .param("id", c.cobranca())
                .update();
        JsonNode paga = app.corpo(app.get(C + "/cobrancas/" + c.cobranca()));
        assertThat(paga.get("linhaDigitavel").isNull()).isTrue();
        assertThat(paga.get("boletoDisponivel").asBoolean()).isFalse();
        assertThat(app.get(C + "/cobrancas/" + c.cobranca() + "/boleto").getStatus())
                .isEqualTo(404);
        // Energia: o que já existe nas faturas; o resto, pendente do módulo de geração.
        JsonNode energia = app.corpo(app.get(C + "/energia"));
        assertThat(energia.at("/competencias/0/energiaCompensadaKwh").decimalValue())
                .isEqualByComparingTo("229");
        assertThat(energia.get("pendentesModuloGeracao").toString()).contains("creditos");
    }

    // ------------------------------------------------------------------ chamados e alteração cadastral

    @Test
    void chamadoEntraNaFilaComoAppEAEquipeRespondePelaTelaDeSempre() {
        long associado = associadoPj();
        AppCliente app = clienteNoAssociado(associado, "REPRESENTANTE", null, true);
        JsonNode aberto = app.corpo(app.post(C + "/chamados", Map.of("texto", "Minha fatura veio alta")));
        long chamado = aberto.at("/chamado/id").asLong();
        assertThat(aberto.at("/chamado/situacao").asString()).isEqualTo("AGUARDANDO");
        assertThat(codigo(app.post(C + "/chamados", Map.of("texto", "outro")))).isEqualTo("CHAMADO_EM_ANDAMENTO");

        JsonNode fila =
                corpo(admin.get("/api/v1/atendimento/atendimentos?visao=AGUARDANDO&maisAntigos=false&tamanho=20"));
        JsonNode item = null;
        for (JsonNode i : fila.get("itens")) {
            if (i.get("id").asLong() == chamado) {
                item = i;
            }
        }
        assertThat(item).as("chamado na fila").isNotNull();
        assertThat(item.get("canal").asString()).isEqualTo("APP");
        assertThat(item.at("/associado/id").asLong()).isEqualTo(associado);

        assertThat(admin.post("/api/v1/atendimento/atendimentos/" + chamado + "/assuncao", null)
                        .getStatus())
                .isEqualTo(204);
        MockHttpServletResponse resposta = admin.post(
                "/api/v1/atendimento/atendimentos/" + chamado + "/mensagens",
                Map.of(
                        "texto",
                        "Vamos verificar.",
                        "chaveIdempotencia",
                        UUID.randomUUID().toString()));
        assertThat(resposta.getStatus()).as(app.corpo(resposta).toString()).isIn(200, 201, 202);

        JsonNode detalhe = app.corpo(app.get(C + "/chamados/" + chamado));
        assertThat(detalhe.at("/chamado/situacao").asString()).isEqualTo("EM_ATENDIMENTO");
        List<String> textos = new ArrayList<>();
        for (JsonNode m : detalhe.get("mensagens")) {
            textos.add(m.get("direcao").asString() + ":" + m.get("autor").asString() + ":"
                    + m.get("texto").asString());
        }
        assertThat(textos).contains("SAIDA:Equipe Em Conta:Vamos verificar.");
        assertThat(textos.getFirst()).startsWith("ENTRADA:").endsWith("Minha fatura veio alta");
        assertThat(app.post(C + "/chamados/" + chamado + "/mensagens", Map.of("texto", "Obrigado"))
                        .getStatus())
                .isEqualTo(201);
    }

    @Test
    void pedidoDeAlteracaoCadastralViraPendenciaSemAlterarOCadastro() {
        long associado = associadoPj();
        String nome =
                corpo(admin.get("/api/v1/associados/" + associado)).get("nome").asString();
        AppCliente app = clienteNoAssociado(associado, "MEMBRO", null, true);
        assertThat(codigo(app.post(C + "/alteracoes-cadastrais", Map.of("alteracoes", Map.of("DOCUMENTO", "x")))))
                .isEqualTo("DADOS_INVALIDOS");
        MockHttpServletResponse pedido = app.post(
                C + "/alteracoes-cadastrais",
                Map.of("alteracoes", Map.of("NOME", "Novo Nome Ltda", "ENDERECO_CIDADE", "Dourados")));
        assertThat(pedido.getStatus()).isEqualTo(201);
        assertThat(app.corpo(pedido).get("situacao").asString()).isEqualTo("EM_ANALISE");
        assertThat(corpo(admin.get("/api/v1/associados/" + associado))
                        .get("nome")
                        .asString())
                .isEqualTo(nome);
        assertThat(jdbc.sql("select count(*) from pendencia where associado_id = :a and regra = 'ALTERACAO_CLIENTE'"
                                + " and situacao = 'ABERTA'")
                        .param("a", associado)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(jdbc.sql("select count(*) from cliente_auditoria where associado_id = :a"
                                + " and acao = 'ALTERACAO_CADASTRAL_SOLICITADA'")
                        .param("a", associado)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        // Membro não gerencia acessos.
        assertThat(codigo(app.get(C + "/acessos"))).isEqualTo("SOMENTE_REPRESENTANTE");
    }

    // ------------------------------------------------------------------ separação das APIs e logs

    @Test
    void tokenDoClienteNaoValeNaApiInternaESessaoInternaNaoValeNaDoCliente() {
        long associado = associadoPj();
        AppCliente app = clienteNoAssociado(associado, "REPRESENTANTE", null, true);
        assertThat(app.getCom("/api/v1/associados/" + associado, "Bearer " + app.tokenAcesso)
                        .getStatus())
                .isIn(401, 403);
        // A sessão interna (cookie) não autentica na API do cliente.
        assertThat(admin.get(C + "/eu").getStatus()).isEqualTo(401);
        // Token adulterado ou de outro emissor: 401.
        String adulterado = app.tokenAcesso.substring(0, app.tokenAcesso.length() - 2) + "xx";
        assertThat(app.getCom(C + "/eu", "Bearer " + adulterado).getStatus()).isEqualTo(401);
        assertThat(app.getCom(C + "/eu", null).getStatus()).isEqualTo(401);
        // Permissão da equipe: só quem tem portal:gerenciar-acessos.
        assertThat(comPermissoes()
                        .get("/api/v1/portal/associados/" + associado + "/acessos")
                        .getStatus())
                .isEqualTo(403);
    }

    @Test
    void logsDaApiDoClienteMascaramDocumentoTokenLinhaDigitavelEPix() {
        // Os eventos vêm direto do Logback (não da saída do console, que depende de quem iniciou o contexto).
        ch.qos.logback.classic.Logger raiz =
                (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("br.com.emconta.portal");
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> eventos =
                new ch.qos.logback.core.read.ListAppender<>();
        eventos.start();
        raiz.addAppender(eventos);
        try {
            Cenario c = cenario();
            String email = emailUnico("log");
            clienteNoAssociado(c.associado(), "REPRESENTANTE", email, true);
            String cpf = jdbc.sql("select cpf from cliente_conta where email = :e")
                    .param("e", email)
                    .query(String.class)
                    .single();
            String cnpj = jdbc.sql("select documento from associado where id = :id")
                    .param("id", c.associado())
                    .query(String.class)
                    .single();
            Map<String, Object> boleto = jdbc.sql("select linha_digitavel, pix_copia_cola from cobranca where id = :id")
                    .param("id", c.cobranca())
                    .query()
                    .singleRow();
            String linha = (String) boleto.get("linha_digitavel");
            String pix = (String) boleto.get("pix_copia_cola");
            assertThat(linha).isNotBlank();
            assertThat(pix).isNotBlank();

            // Login pelo CPF (com uma tentativa errada antes), meus dados e a cobrança com linha digitável e Pix.
            AppCliente app = new AppCliente(mvc, json);
            app.post(C + "/auth/login", Map.of("login", cpf, "senha", "senha errada 12345"));
            app.sessao(app.post(C + "/auth/login", Map.of("login", cpf, "senha", SENHA_CLIENTE)));
            assertThat(app.get(C + "/eu").getStatus()).isEqualTo(200);
            assertThat(app.get(C + "/cobrancas/" + c.cobranca()).getStatus()).isEqualTo(200);

            List<String> linhas = eventos.list.stream()
                    .map(ch.qos.logback.classic.spi.ILoggingEvent::getFormattedMessage)
                    .toList();
            String logs = String.join("\n", linhas);
            // Sem linhas da rota do cliente, o teste não prova nada: falha.
            assertThat(linhas).as("linhas de log da API do cliente").isNotEmpty();
            assertThat(logs)
                    .contains("login recusado para " + br.com.emconta.portal.nucleo.Mascaras.cpf(cpf))
                    .contains("login aceito para " + br.com.emconta.portal.nucleo.Mascaras.cpf(cpf))
                    .contains("sessão aberta para a conta ")
                    .contains("associado " + br.com.emconta.portal.nucleo.Mascaras.documento(cnpj))
                    .contains("linha digitável " + br.com.emconta.portal.nucleo.Mascaras.linhaDigitavel(linha))
                    .contains("Pix " + br.com.emconta.portal.nucleo.Mascaras.pix(pix));
            assertThat(logs)
                    .doesNotContain(cpf)
                    .doesNotContain(formatarCpf(cpf))
                    .doesNotContain(cnpj)
                    .doesNotContain(email)
                    .doesNotContain(app.tokenAcesso)
                    .doesNotContain(app.refreshToken)
                    .doesNotContain(linha)
                    .doesNotContain(linha.replaceAll("[^0-9]", ""))
                    .doesNotContain(pix);
            // Nenhum token, nem cru nem em parte: nenhum trecho de 8 caracteres de qualquer um deles.
            for (String token : List.of(app.tokenAcesso, app.refreshToken)) {
                for (int i = 0; i + 8 <= token.length(); i++) {
                    assertThat(logs).as("trecho do token").doesNotContain(token.substring(i, i + 8));
                }
            }
        } finally {
            raiz.detachAppender(eventos);
        }
    }

    // ------------------------------------------------------------------ apoio

    private record Cenario(long associado, long uc, long fatura, long cobranca, long contrato, long documento) {}

    /**
     * Associado PJ com UC, fatura conferida, cobrança registrada e disponibilizada, contrato enviado e documento
     * visível ao cliente.
     */
    private Cenario cenario() {
        long[] au = associadoComUc(admin);
        jdbc.sql(
                        "update associado set endereco_cep = '79000000', endereco_logradouro = 'Rua A', endereco_numero = '1',"
                                + " endereco_bairro = 'Centro', endereco_cidade = 'Campo Grande', endereco_uf = 'MS' where id = :id")
                .param("id", au[0])
                .update();
        long versao =
                corpo(admin.get("/api/v1/associados/" + au[0])).get("versao").asLong();
        assertThat(admin.put(
                                "/api/v1/associados/" + au[0] + "/modelo-comercial",
                                Map.of("versao", versao, "modelo", "ASSOCIACAO"))
                        .getStatus())
                .isEqualTo(200);
        YearMonth competencia = YearMonth.now().plusMonths(1 + MES.getAndIncrement() % 12);
        MockHttpServletResponse fatura = admin.post(
                "/api/v1/faturas",
                Map.of(
                        "ucId",
                        au[1],
                        "competencia",
                        competencia.toString(),
                        "valorConta",
                        191.93,
                        "energiaCompensadaKwh",
                        new BigDecimal("229"),
                        "tarifaKwh",
                        new BigDecimal("1.309830")));
        assertThat(fatura.getStatus()).isEqualTo(201);
        long faturaId = jdbc.sql("select id from fatura_concessionaria where uc_id = :uc and vigente")
                .param("uc", au[1])
                .query(Long.class)
                .single();
        jdbc.sql("update fatura_concessionaria set conferencia = 'CONFERIDA', conferida_em = :agora where id = :id")
                .param("agora", Timestamp.from(Instant.now()))
                .param("id", faturaId)
                .update();
        MockHttpServletResponse emitida =
                admin.post("/api/v1/cobrancas", Map.of("ucId", au[1], "competencia", competencia.toString()));
        assertThat(emitida.getStatus()).isEqualTo(201);
        long cobranca = corpo(emitida).at("/resumo/id").asLong();
        assertThat(admin.post("/api/v1/cobrancas/" + cobranca + "/disponibilizacao", Map.of("canais", List.of("EMAIL")))
                        .getStatus())
                .isEqualTo(200);

        long autor = jdbc.sql("select id from usuario where email = :e")
                .param("e", emailDoAdmin())
                .query(Long.class)
                .single();
        Instant agora = Instant.now();
        String nomeModelo = "Modelo " + UUID.randomUUID();
        jdbc.sql("insert into modelo_documento (nome, chave_nome, tipo, criado_em, criado_por, atualizado_em,"
                        + " atualizado_por) values (:n, :n, 'ADESAO', :agora, :u, :agora, :u)")
                .param("n", nomeModelo)
                .param("agora", Timestamp.from(agora))
                .param("u", autor)
                .update();
        long modelo = jdbc.sql("select id from modelo_documento where nome = :n")
                .param("n", nomeModelo)
                .query(Long.class)
                .single();
        String chaveContrato = "contratos/teste-" + UUID.randomUUID();
        jdbc.sql("insert into contrato (associado_id, tipo, modelo_id, modelo_nome, modelo_versao, situacao,"
                        + " documento_chave, documento_tamanho, criado_em, criado_por, enviado_em) values (:a, 'ADESAO',"
                        + " :m, :n, 1, 'AGUARDANDO', :chave, 10, :agora, :u, :agora)")
                .param("a", au[0])
                .param("m", modelo)
                .param("n", nomeModelo)
                .param("chave", chaveContrato)
                .param("agora", Timestamp.from(agora))
                .param("u", autor)
                .update();
        long contrato = jdbc.sql("select id from contrato where documento_chave = :c")
                .param("c", chaveContrato)
                .query(Long.class)
                .single();
        String chaveDoc = "documentos/teste-" + UUID.randomUUID();
        jdbc.sql("insert into associado_documento (associado_id, tipo, nome_arquivo, formato, tamanho, sha256,"
                        + " chave_objeto, enviado_em, enviado_por, visivel_cliente) values (:a, 'CONTRATO_SOCIAL',"
                        + " 'contrato-social.pdf', 'PDF', 10, :sha, :chave, :agora, :u, true)")
                .param("a", au[0])
                .param("sha", "0".repeat(64))
                .param("chave", chaveDoc)
                .param("agora", Timestamp.from(agora))
                .param("u", autor)
                .update();
        long documento = jdbc.sql("select id from associado_documento where chave_objeto = :c")
                .param("c", chaveDoc)
                .query(Long.class)
                .single();
        return new Cenario(au[0], au[1], faturaId, cobranca, contrato, documento);
    }

    private String emailAdmin;

    @Override
    protected Navegador administrador() {
        emailAdmin = emailUnico("adm");
        criarAtivo(emailAdmin, Perfil.ADMINISTRADOR);
        return logado(emailAdmin);
    }

    private String emailDoAdmin() {
        return emailAdmin;
    }

    private long associadoPj() {
        return corpo(admin.post(
                        "/api/v1/associados",
                        Map.of("tipo", "PJ", "documento", cnpjValido(), "nome", "Empresa " + UUID.randomUUID())))
                .get("id")
                .asLong();
    }

    private AppCliente clienteNoAssociado(long associado, String papel, String email) {
        return clienteNoAssociado(associado, papel, email, false);
    }

    /** Conta criada direto no banco (o fluxo do convite tem teste próprio), já logada pelo app. */
    private AppCliente clienteNoAssociado(long associado, String papel, String email, boolean aceitarTermos) {
        String emailConta = email == null ? emailUnico("cli") : email;
        String cpf = cpfValido();
        Instant agora = Instant.now();
        jdbc.sql("insert into cliente_conta (nome, email, cpf, senha_hash, situacao, termos_versao, termos_aceitos_em,"
                        + " termos_ip, criada_em, atualizada_em) values ('Pessoa Cliente', :e, :cpf, :h, 'ATIVA', :tv, :ta,"
                        + " :ip, :agora, :agora)")
                .param("e", emailConta)
                .param("cpf", cpf)
                .param("h", passwordEncoder.encode(SENHA_CLIENTE))
                .param("tv", aceitarTermos ? termos : null)
                .param("ta", aceitarTermos ? Timestamp.from(agora) : null)
                .param("ip", aceitarTermos ? "127.0.0.1" : null)
                .param("agora", Timestamp.from(agora))
                .update();
        long conta = jdbc.sql("select id from cliente_conta where email = :e")
                .param("e", emailConta)
                .query(Long.class)
                .single();
        jdbc.sql("insert into cliente_acesso (conta_id, associado_id, papel, concedido_em) values (:c, :a, :p, :agora)")
                .param("c", conta)
                .param("a", associado)
                .param("p", papel)
                .param("agora", Timestamp.from(agora))
                .update();
        AppCliente app = new AppCliente(mvc, json);
        MockHttpServletResponse login =
                app.post(C + "/auth/login", Map.of("login", emailConta, "senha", SENHA_CLIENTE));
        assertThat(login.getStatus()).isEqualTo(200);
        app.sessao(login);
        return app;
    }

    private int publicarTermos() {
        MockHttpServletResponse r =
                admin.post("/api/v1/portal/termos", Map.of("texto", "Termos de uso de teste " + UUID.randomUUID()));
        assertThat(r.getStatus()).isEqualTo(201);
        return corpo(r).get("versao").asInt();
    }

    private Mailpit mailpit() {
        return new Mailpit(mailpitApi, json);
    }

    private String aguardarCodigo(String email, int quantidade) {
        Pattern padrao = Pattern.compile("\\n\\s*(\\d{6})\\s*\\n");
        Instant limite = Instant.now().plusSeconds(15);
        while (Instant.now().isBefore(limite)) {
            List<String> textos = mailpit().mensagens(email);
            if (textos.size() >= quantidade) {
                Matcher m = padrao.matcher(textos.getFirst());
                if (m.find()) {
                    return m.group(1);
                }
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        throw new AssertionError("Nenhum código no e-mail");
    }

    private List<Long> ids(MockHttpServletResponse resposta) {
        assertThat(resposta.getStatus()).isEqualTo(200);
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : corpo(resposta)) {
            ids.add(item.get("id").asLong());
        }
        return ids;
    }

    private static String cpfValido() {
        while (true) {
            StringBuilder base = new StringBuilder();
            for (int i = 0; i < 9; i++) {
                base.append(ThreadLocalRandom.current().nextInt(10));
            }
            String com10 = base.toString() + dv(base.toString());
            String cpf = com10 + dv(com10);
            if (cpf.chars().distinct().count() > 1) {
                return cpf;
            }
        }
    }

    private static int dv(String digitos) {
        int soma = 0;
        for (int i = 0; i < digitos.length(); i++) {
            soma += (digitos.charAt(i) - '0') * (digitos.length() + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    private static String formatarCpf(String cpf) {
        return cpf.substring(0, 3) + "." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-" + cpf.substring(9);
    }
}

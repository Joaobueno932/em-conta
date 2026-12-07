package br.com.emconta.integracoes.s360;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.emconta.integracoes.FalhaS360;
import br.com.emconta.integracoes.PagamentosS360;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Contrato do adaptador HTTP com um servidor controlado, a partir dos campos informados pela Devex (exemplos
 * montados; os campos "a confirmar" seguem docs/integracao-devex.md): login com tenant, token Bearer, renovação
 * diante de 401, envelope v1 recusado, erro v2, escrita sem resposta (incerta) e leitura repetida uma vez.
 */
class Solucao360HttpTests {

    private final JsonMapper json = JsonMapper.builder().build();
    private HttpServer servidor;
    private final Map<String, Resposta> rotas = new ConcurrentHashMap<>();
    private final List<Pedido> pedidos = new CopyOnWriteArrayList<>();
    private final AtomicInteger logins = new AtomicInteger();
    private Solucao360Http cliente;

    record Resposta(int status, String corpo, long atrasoMs) {}

    record Pedido(String metodo, String rota, String tenant, String autorizacao, String corpo) {}

    @BeforeEach
    void iniciar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", this::atender);
        servidor.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        servidor.start();
        rotas.put("POST /api/v2/security/tokens", new Resposta(200, """
                {"token":"tk-1","refreshToken":"rf-1","refreshTokenExpiryTime":"2099-01-01T00:00:00Z"}""", 0));
        S360Properties p = new S360Properties(
                "REAL",
                URI.create("http://127.0.0.1:" + servidor.getAddress().getPort()),
                "tenant-teste",
                "servico@exemplo.com.br",
                "67999990000",
                "senha-de-teste",
                "1",
                "2",
                "3",
                "4",
                "5",
                "6",
                "7",
                "8",
                "9",
                "10",
                "11",
                "12",
                Duration.ofSeconds(2),
                Duration.ofMillis(400));
        cliente = new Solucao360Http(p, json, Clock.systemUTC());
        cliente.conferirConfiguracao();
    }

    @AfterEach
    void parar() {
        servidor.stop(0);
    }

    private void atender(HttpExchange troca) throws IOException {
        String chave = troca.getRequestMethod() + " " + troca.getRequestURI().getPath();
        String corpo = new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        pedidos.add(new Pedido(
                troca.getRequestMethod(),
                troca.getRequestURI().toString(),
                troca.getRequestHeaders().getFirst("tenant"),
                troca.getRequestHeaders().getFirst("Authorization"),
                corpo));
        if (chave.equals("POST /api/v2/security/tokens")) {
            logins.incrementAndGet();
        }
        Resposta r = rotas.getOrDefault(chave, new Resposta(404, "", 0));
        if (r.atrasoMs() > 0) {
            try {
                Thread.sleep(r.atrasoMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] bytes = r.corpo().getBytes(StandardCharsets.UTF_8);
        troca.getResponseHeaders().add("Content-Type", "application/json");
        troca.sendResponseHeaders(r.status(), bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            troca.getResponseBody().write(bytes);
        }
        troca.close();
    }

    @Test
    void criaTituloComTenantBearerECamposDoContrato() {
        rotas.put("POST /api/v2/fin/titulos/avulso/outros", new Resposta(200, "{\"id\":4321}", 0));
        String id = cliente.criarTitulo(new PagamentosS360.NovoTitulo(
                "77", LocalDate.of(2026, 11, 10), "COB-2610-0001 · Em Conta", new BigDecimal("254.93")));
        assertThat(id).isEqualTo("4321");
        Pedido login = pedidos.getFirst();
        assertThat(login.tenant()).isEqualTo("tenant-teste");
        assertThat(json.readTree(login.corpo()).get("phoneNumber").asString()).isEqualTo("67999990000");
        Pedido titulo = pedidos.get(1);
        assertThat(titulo.tenant()).isEqualTo("tenant-teste");
        assertThat(titulo.autorizacao()).isEqualTo("Bearer tk-1");
        JsonNode corpo = json.readTree(titulo.corpo());
        assertThat(corpo.get("pessoaId").asLong()).isEqualTo(77);
        assertThat(corpo.get("convenioCobrancaId").asLong()).isEqualTo(7);
        assertThat(corpo.get("historico").asString()).contains("COB-2610-0001");
        assertThat(corpo.get("dataVencimento").asString()).isEqualTo("2026-11-10");
        assertThat(corpo.at("/itens/0/valorUnitario").decimalValue()).isEqualByComparingTo("254.93");
        assertThat(corpo.at("/itens/0/contaOrcamentariaId").asLong()).isEqualTo(12);
    }

    @Test
    void renovaOTokenDiante401ERepeteUmaVez() {
        AtomicInteger chamadas = new AtomicInteger();
        servidor.removeContext("/");
        servidor.createContext("/", troca -> {
            if (troca.getRequestURI().getPath().equals("/api/v1/financas/titulos/9")
                    && chamadas.incrementAndGet() == 1) {
                troca.getRequestBody().readAllBytes();
                troca.sendResponseHeaders(401, -1);
                troca.close();
                return;
            }
            atender(troca);
        });
        rotas.put("POST /api/v2/security/tokens/refresh", new Resposta(200, """
                {"token":"tk-2","refreshToken":"rf-2","refreshTokenExpiryTime":"2099-01-01T00:00:00Z"}""", 0));
        rotas.put("GET /api/v1/financas/titulos/9", new Resposta(200, """
                {"isSuccess":true,"data":{"id":9,"situacao":0,"boleto":{"id":55},"historico":"COB-1"}}""", 0));
        PagamentosS360.Titulo t = cliente.titulo("9").orElseThrow();
        assertThat(t.boletoId()).isEqualTo("55");
        assertThat(t.situacao()).isZero();
        assertThat(pedidos.getLast().autorizacao()).isEqualTo("Bearer tk-2");
    }

    @Test
    void envelopeRecusadoEErroV2ViramRecusaComNotificacoes() {
        rotas.put("POST /api/v1/financas/boletos/criar", new Resposta(200, """
                {"isSuccess":false,"message":"Não foi possível gerar","notifications":[{"message":"Convênio inativo"}]}""", 0));
        assertThatThrownBy(() -> cliente.solicitarBoleto("10")).isInstanceOfSatisfying(FalhaS360.class, f -> {
            assertThat(f.tipo()).isEqualTo(FalhaS360.Tipo.RECUSADA);
            assertThat(f.notificacoes()).containsExactly("Convênio inativo");
        });
        rotas.put("POST /api/v2/fin/titulos/avulso/outros", new Resposta(400, """
                {"title":"Validation","errors":{"dataVencimento":["Data inválida"]}}""", 0));
        assertThatThrownBy(() ->
                        cliente.criarTitulo(new PagamentosS360.NovoTitulo("1", LocalDate.now(), "h", BigDecimal.ONE)))
                .isInstanceOfSatisfying(FalhaS360.class, f -> {
                    assertThat(f.tipo()).isEqualTo(FalhaS360.Tipo.RECUSADA);
                    assertThat(f.notificacoes()).containsExactly("dataVencimento: Data inválida");
                });
    }

    @Test
    void escritaSemRespostaEIncertaELeituraRepeteUmaVez() {
        rotas.put("POST /api/v2/fin/titulos/avulso/outros", new Resposta(200, "{\"id\":1}", 1500));
        assertThatThrownBy(() ->
                        cliente.criarTitulo(new PagamentosS360.NovoTitulo("1", LocalDate.now(), "h", BigDecimal.ONE)))
                .isInstanceOfSatisfying(
                        FalhaS360.class, f -> assertThat(f.tipo()).isEqualTo(FalhaS360.Tipo.INCERTA));
        long titulos = pedidos.stream()
                .filter(p -> p.rota().equals("/api/v2/fin/titulos/avulso/outros"))
                .count();
        assertThat(titulos).isEqualTo(1);

        rotas.put("GET /api/v1/financas/boletos/5", new Resposta(503, "", 0));
        assertThatThrownBy(() -> cliente.boleto("5"))
                .isInstanceOfSatisfying(
                        FalhaS360.class, f -> assertThat(f.tipo()).isEqualTo(FalhaS360.Tipo.INDISPONIVEL));
        assertThat(pedidos.stream().filter(p -> p.rota().equals("/api/v1/financas/boletos/5")))
                .hasSize(2);
    }

    @Test
    void leBoletoComValoresPagosDiscriminados() {
        rotas.put("GET /api/v1/financas/boletos/5", new Resposta(200, """
                {"id":5,"linhaDigitavel":"00190.00009 01234.567890 12345.678901 1 00000000025493",
                 "codigoBarra":"00191000000000254930000001234567890123456789","codigoPix":"000201...",
                 "nossoNumero":"123","dataVencimento":"2026-11-10T00:00:00","valor":254.93,"situacaoBoleto":1,
                 "statusCnab":4,"valorPago":258.43,"dataBaixa":"2026-11-12","dataCompensacao":"2026-11-13",
                 "valorJurosPago":1.50,"valorMultaPago":2.00,"valorDescontoPago":0,"valorAcrescimoPago":0}""", 0));
        PagamentosS360.Boleto b = cliente.boleto("5").orElseThrow();
        assertThat(b.situacao()).isEqualTo(PagamentosS360.SituacaoBoleto.BAIXADO);
        assertThat(b.dataVencimento()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(b.valorJurosPago()).isEqualByComparingTo("1.50");
        assertThat(b.valorMultaPago()).isEqualByComparingTo("2.00");
        assertThat(b.codigoPix()).isNotNull();
        assertThat(cliente.boleto("999")).isEmpty();
    }

    @Test
    void naoSobeSemConfiguracaoENaoMostraValores() {
        S360Properties vazia = new S360Properties(
                "REAL",
                null,
                null,
                null,
                null,
                "segredo",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                Duration.ofSeconds(1),
                Duration.ofSeconds(1));
        List<String> faltando = new ArrayList<>(vazia.faltando());
        assertThat(faltando).contains("emconta.s360.url", "emconta.s360.tenant").doesNotContain("emconta.s360.senha");
        assertThatThrownBy(() -> new Solucao360Http(vazia, json, Clock.systemUTC()).conferirConfiguracao())
                .hasMessageNotContaining("segredo");
        assertThat(vazia.toString()).doesNotContain("segredo");
    }
}

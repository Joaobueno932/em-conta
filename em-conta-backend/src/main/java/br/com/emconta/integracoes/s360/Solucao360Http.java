package br.com.emconta.integracoes.s360;

import br.com.emconta.integracoes.FalhaS360;
import br.com.emconta.integracoes.FalhaS360.Tipo;
import br.com.emconta.integracoes.PagamentosS360;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Adaptador HTTP da Solução 360 ({@code emconta.s360.provedor = REAL}). Implementa o que a Devex informou:
 *
 * <ul>
 *   <li>login em {@code POST /api/v2/security/tokens} (cabeçalho {@code tenant}, corpo {@code email, phoneNumber,
 *       password}) e renovação em {@code /api/v2/security/tokens/refresh}; o token fica em memória e é renovado
 *       uma vez diante de 401 (renovação, ou novo login se a renovação falhar);
 *   <li>envelope v1 {@code {isSuccess, notifications, message, data}} e erros v2 (4xx com {@code title}/{@code
 *       errors}): ambos viram {@link FalhaS360} {@code RECUSADA} com as notificações;
 *   <li>tempo de conexão e de resposta configuráveis (5 s e 20 s); leituras repetem uma vez, escritas não (sem
 *       resposta, a escrita é {@code INCERTA}).
 * </ul>
 *
 * <p>Campos e rotas marcados "a confirmar" em {@code docs/integracao-devex.md} seguem a melhor leitura do que foi
 * informado e precisam ser conferidos na homologação. Logs levam método, rota e status, nunca corpo, token ou
 * documento.
 */
@Component
@ConditionalOnProperty(name = "emconta.s360.provedor", havingValue = "REAL")
class Solucao360Http implements PagamentosS360 {

    private static final Logger log = LoggerFactory.getLogger(Solucao360Http.class);
    private static final Pattern NUMERICO = Pattern.compile("\\d{1,18}");

    private final S360Properties p;
    private final JsonMapper json;
    private final Clock clock;
    private final HttpClient http;

    private String token;
    private String tokenExpirado;
    private String refreshToken;
    private Instant refreshValidoAte;

    Solucao360Http(S360Properties propriedades, JsonMapper json, Clock clock) {
        this.p = propriedades;
        this.json = json;
        this.clock = clock;
        this.http = HttpClient.newBuilder()
                .connectTimeout(propriedades.timeoutConexao())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @PostConstruct
    void conferirConfiguracao() {
        List<String> faltando = p.faltando();
        if (!faltando.isEmpty()) {
            throw new IllegalStateException(
                    "Solução 360 com provedor REAL sem configuração obrigatória: " + String.join(", ", faltando));
        }
    }

    @Override
    public String provedor() {
        return "REAL";
    }

    // ------------------------------------------------------------------ pessoas

    @Override
    public Optional<String> localizarPessoa(Pagador pagador) {
        // PJ: consultar por CNPJ (rota informada). PF: por CPF na API de Pessoas (rota e parâmetro a confirmar).
        String rota = pagador.pessoaJuridica()
                ? "/api/v1/pessoas/pessoas-juridicas/consultar?cnpj=" + url(pagador.documento())
                : "/api/v1/pessoas/pessoas-fisicas/consultar?cpf=" + url(pagador.documento());
        JsonNode resposta = ler(rota).orElse(null);
        if (resposta == null) {
            return Optional.empty();
        }
        JsonNode dados = dados(resposta);
        if (dados.isArray()) {
            for (JsonNode item : dados) {
                String id = texto(item, "id");
                if (id != null) {
                    return Optional.of(id);
                }
            }
            return Optional.empty();
        }
        return Optional.ofNullable(texto(dados, "id"));
    }

    @Override
    public String criarPessoa(Pagador pagador) {
        ObjectNode corpo = json.createObjectNode();
        if (pagador.pessoaJuridica()) {
            corpo.put("razaoSocial", pagador.nome());
            corpo.put("nomeFantasia", pagador.nome());
            corpo.put("cnpj", pagador.documento());
        } else {
            corpo.put("nome", pagador.nome());
            corpo.put("cpf", pagador.documento());
        }
        corpo.put("email", pagador.email());
        corpo.put("telefone", pagador.telefone());
        String rota = pagador.pessoaJuridica()
                ? "/api/v1/pessoas/pessoas-juridicas"
                : "/api/v1/pessoas/pessoas-fisicas/simplificado";
        String pessoaId = idDe(escrever("POST", rota, corpo), "pessoa");
        ObjectNode endereco = json.createObjectNode();
        endereco.put("pessoaId", pessoaId);
        endereco.put("cep", pagador.cep());
        endereco.put("logradouro", pagador.logradouro());
        endereco.put("numero", pagador.numero());
        endereco.put("complemento", pagador.complemento());
        endereco.put("bairro", pagador.bairro());
        endereco.put("cidade", pagador.cidade());
        endereco.put("uf", pagador.uf());
        endereco.put("principal", true);
        escrever("POST", "/api/v1/pessoas/pessoas-enderecos", endereco);
        return pessoaId;
    }

    // ------------------------------------------------------------------ títulos e boletos

    @Override
    public String criarTitulo(NovoTitulo titulo) {
        ObjectNode corpo = json.createObjectNode();
        id(corpo, "empresaId", p.empresaId());
        id(corpo, "unidadeNegocioId", p.unidadeNegocioId());
        id(corpo, "pessoaId", titulo.pessoaId());
        id(corpo, "tipoTituloId", p.tipoTituloId());
        id(corpo, "servicoFinanceiroId", p.servicoFinanceiroId());
        id(corpo, "formaPagamentoId", p.formaPagamentoId());
        id(corpo, "contaCorrenteId", p.contaCorrenteId());
        id(corpo, "convenioCobrancaId", p.convenioCobrancaId());
        corpo.put("dataVencimento", titulo.vencimento().toString());
        corpo.put("historico", titulo.historico());
        ArrayNode itens = corpo.putArray("itens");
        ObjectNode item = itens.addObject();
        id(item, "produtoId", p.produtoId());
        id(item, "unidadeId", p.unidadeId());
        id(item, "centroId", p.centroId());
        item.put("quantidade", 1);
        item.put("valorUnitario", titulo.valor());
        id(item, "contaContabilId", p.contaContabilId());
        id(item, "contaOrcamentariaId", p.contaOrcamentariaId());
        return idDe(escrever("POST", "/api/v2/fin/titulos/avulso/outros", corpo), "título");
    }

    @Override
    public Optional<Titulo> titulo(String id) {
        return ler("/api/v1/financas/titulos/" + url(id)).map(r -> titulo(dados(r)));
    }

    @Override
    public List<Titulo> titulosDaPessoa(String pessoaId) {
        List<Titulo> titulos = new ArrayList<>();
        ler("/api/v1/financas/titulos/pessoa/" + url(pessoaId)).ifPresent(r -> {
            JsonNode dados = dados(r);
            JsonNode lista = dados.isArray() ? dados : dados.path("items");
            for (JsonNode t : lista) {
                titulos.add(titulo(t));
            }
        });
        return titulos;
    }

    private Titulo titulo(JsonNode t) {
        return new Titulo(
                texto(t, "id"),
                inteiro(t, "situacao"),
                boletoDoTitulo(t),
                texto(t, "historico"),
                data(t, "dataVencimento"),
                decimal(t, "valor"));
    }

    /** O campo {@code boleto} do título: id simples ou objeto com {@code id} (formato a confirmar). */
    private static String boletoDoTitulo(JsonNode t) {
        JsonNode boleto = t.path("boleto");
        if (boleto.isObject()) {
            return texto(boleto, "id");
        }
        if (boleto.isMissingNode() || boleto.isNull()) {
            return texto(t, "boletoId");
        }
        String valor = boleto.asString("");
        return valor.isBlank() ? null : valor;
    }

    @Override
    public void solicitarBoleto(String tituloId) {
        ObjectNode corpo = json.createObjectNode();
        ArrayNode ids = corpo.putArray("titulosIds");
        if (NUMERICO.matcher(tituloId).matches()) {
            ids.add(Long.parseLong(tituloId));
        } else {
            ids.add(tituloId);
        }
        corpo.put("registrar", true);
        escrever("POST", "/api/v1/financas/boletos/criar", corpo);
    }

    @Override
    public Optional<Boleto> boleto(String id) {
        return ler("/api/v1/financas/boletos/" + url(id)).map(r -> {
            JsonNode b = dados(r);
            return new Boleto(
                    Optional.ofNullable(texto(b, "id")).orElse(id),
                    texto(b, "linhaDigitavel"),
                    texto(b, "codigoBarra"),
                    texto(b, "codigoPix"),
                    texto(b, "qrCodePix"),
                    texto(b, "nossoNumero"),
                    data(b, "dataVencimento"),
                    decimal(b, "valor"),
                    inteiro(b, "situacaoBoleto"),
                    inteiro(b, "statusCnab"),
                    decimal(b, "valorPago"),
                    data(b, "dataBaixa"),
                    data(b, "dataCompensacao"),
                    decimal(b, "valorJurosPago"),
                    decimal(b, "valorMultaPago"),
                    decimal(b, "valorDescontoPago"),
                    decimal(b, "valorAcrescimoPago"));
        });
    }

    @Override
    public byte[] pdfBoleto(String boletoId) {
        HttpResponse<byte[]> resposta = enviar("GET", "/api/v1/financas/boletos/" + url(boletoId) + "/pdf", null, true);
        if (resposta.statusCode() / 100 != 2) {
            throw falhaDe(resposta.statusCode(), resposta.body(), false);
        }
        return resposta.body();
    }

    @Override
    public void cancelarBoleto(String boletoId) {
        ObjectNode corpo = json.createObjectNode();
        ArrayNode ids = corpo.putArray("boletosIds");
        adicionarId(ids, boletoId);
        escrever("POST", "/api/v1/financas/boletos/cancelar", corpo);
    }

    @Override
    public void cancelarTitulo(String tituloId) {
        // Corpo a confirmar: a rota foi informada, o formato segue o de boletos/cancelar.
        ObjectNode corpo = json.createObjectNode();
        ArrayNode ids = corpo.putArray("titulosIds");
        adicionarId(ids, tituloId);
        escrever("POST", "/api/v1/financas/titulos/cancelar", corpo);
    }

    @Override
    public void alterarVencimento(String tituloId, LocalDate novoVencimento) {
        // Corpo a confirmar com a Devex.
        ObjectNode corpo = json.createObjectNode();
        id(corpo, "tituloId", tituloId);
        corpo.put("novaDataVencimento", novoVencimento.toString());
        escrever("POST", "/api/v1/financas/titulos/alterar-vencimento", corpo);
    }

    // ------------------------------------------------------------------ links Pix

    @Override
    public LinkPix criarLinkPix(NovoLinkPix link) {
        // Corpo a confirmar com a Devex; a resposta traz pixCopiaCola, pixTxId e linkValidoAte.
        ObjectNode corpo = json.createObjectNode();
        id(corpo, "pessoaId", link.pessoaId());
        id(corpo, "empresaId", p.empresaId());
        id(corpo, "contaCorrenteId", p.contaCorrenteId());
        corpo.put("valor", link.valor());
        corpo.put("descricao", link.descricao());
        corpo.put("dataValidade", link.validoAte().toString());
        JsonNode d = dados(escrever("POST", "/api/v1/financas/links-pagamento/pix", corpo));
        String guid = Optional.ofNullable(texto(d, "guid")).orElse(texto(d, "id"));
        if (guid == null) {
            throw new FalhaS360(Tipo.INCERTA, "Link Pix criado sem identificador na resposta", List.of());
        }
        return new LinkPix(guid, texto(d, "pixCopiaCola"), texto(d, "pixTxId"), instante(texto(d, "linkValidoAte")));
    }

    @Override
    public String situacaoPix(String guid) {
        return ler("/api/v1/financas/links-pagamento/consultar-status-pix/" + url(guid))
                .map(r -> {
                    JsonNode d = dados(r);
                    if (d.isValueNode()) {
                        return d.asString("");
                    }
                    return Optional.ofNullable(texto(d, "status")).orElse(texto(d, "situacao"));
                })
                .orElse(null);
    }

    // ------------------------------------------------------------------ HTTP

    /** GET com uma nova tentativa; 404 vira vazio. */
    private Optional<JsonNode> ler(String rota) {
        HttpResponse<byte[]> resposta;
        try {
            resposta = enviar("GET", rota, null, true);
        } catch (FalhaS360 primeira) {
            if (primeira.tipo() != Tipo.INDISPONIVEL) {
                throw primeira;
            }
            resposta = enviar("GET", rota, null, true);
        }
        if (resposta.statusCode() / 100 == 5) {
            resposta = enviar("GET", rota, null, true);
        }
        if (resposta.statusCode() == 404) {
            return Optional.empty();
        }
        if (resposta.statusCode() / 100 != 2) {
            throw falhaDe(resposta.statusCode(), resposta.body(), false);
        }
        JsonNode corpo = arvore(resposta.body());
        conferirEnvelope(corpo, false);
        return Optional.of(corpo);
    }

    /** POST sem nova tentativa: sem resposta, a escrita é incerta. */
    private JsonNode escrever(String metodo, String rota, JsonNode corpo) {
        HttpResponse<byte[]> resposta = enviar(metodo, rota, json.writeValueAsBytes(corpo), false);
        if (resposta.statusCode() / 100 != 2) {
            throw falhaDe(resposta.statusCode(), resposta.body(), true);
        }
        JsonNode arvore = resposta.body().length == 0 ? json.createObjectNode() : arvore(resposta.body());
        conferirEnvelope(arvore, true);
        return arvore;
    }

    private HttpResponse<byte[]> enviar(String metodo, String rota, byte[] corpo, boolean leitura) {
        HttpResponse<byte[]> resposta = chamar(metodo, rota, corpo, leitura, tokenValido());
        if (resposta.statusCode() == 401) {
            invalidarToken();
            resposta = chamar(metodo, rota, corpo, leitura, tokenValido());
        }
        log.info("Solução 360: {} {} -> {}", metodo, semConsulta(rota), resposta.statusCode());
        return resposta;
    }

    private HttpResponse<byte[]> chamar(String metodo, String rota, byte[] corpo, boolean leitura, String bearer) {
        HttpRequest.Builder pedido = HttpRequest.newBuilder(URI.create(base() + rota))
                .timeout(p.timeoutResposta())
                .header("tenant", p.tenant())
                .header("Accept", "application/json");
        if (bearer != null) {
            pedido.header("Authorization", "Bearer " + bearer);
        }
        if (corpo == null) {
            pedido.method(metodo, HttpRequest.BodyPublishers.noBody());
        } else {
            pedido.header("Content-Type", "application/json")
                    .method(metodo, HttpRequest.BodyPublishers.ofByteArray(corpo));
        }
        try {
            return http.send(pedido.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            log.warn(
                    "Solução 360: {} {} sem resposta ({})",
                    metodo,
                    semConsulta(rota),
                    e.getClass().getSimpleName());
            throw new FalhaS360(leitura ? Tipo.INDISPONIVEL : Tipo.INCERTA, "Solução 360 sem resposta", List.of());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FalhaS360(leitura ? Tipo.INDISPONIVEL : Tipo.INCERTA, "Chamada interrompida", List.of());
        }
    }

    // ------------------------------------------------------------------ token

    private synchronized String tokenValido() {
        if (token == null) {
            if (refreshToken != null && refreshValidoAte != null && refreshValidoAte.isAfter(clock.instant())) {
                try {
                    renovar();
                } catch (FalhaS360 e) {
                    entrar();
                }
            } else {
                entrar();
            }
        }
        return token;
    }

    private synchronized void invalidarToken() {
        tokenExpirado = token;
        token = null;
    }

    private void entrar() {
        ObjectNode corpo = json.createObjectNode();
        corpo.put("email", p.email());
        corpo.put("phoneNumber", p.telefone());
        corpo.put("password", p.senha());
        guardarToken(autenticar("/api/v2/security/tokens", corpo));
    }

    private void renovar() {
        ObjectNode corpo = json.createObjectNode();
        corpo.put("token", tokenExpirado == null ? "" : tokenExpirado);
        corpo.put("refreshToken", refreshToken);
        guardarToken(autenticar("/api/v2/security/tokens/refresh", corpo));
    }

    private JsonNode autenticar(String rota, JsonNode corpo) {
        HttpResponse<byte[]> resposta = chamar("POST", rota, json.writeValueAsBytes(corpo), true, null);
        log.info("Solução 360: POST {} -> {}", rota, resposta.statusCode());
        if (resposta.statusCode() / 100 != 2) {
            throw new FalhaS360(
                    resposta.statusCode() / 100 == 4 ? Tipo.RECUSADA : Tipo.INDISPONIVEL,
                    "Autenticação na Solução 360 recusada (HTTP " + resposta.statusCode() + ")",
                    List.of());
        }
        return dados(arvore(resposta.body()));
    }

    private void guardarToken(JsonNode dados) {
        String novo = texto(dados, "token");
        if (novo == null) {
            throw new FalhaS360(Tipo.INDISPONIVEL, "Autenticação na Solução 360 sem token", List.of());
        }
        token = novo;
        refreshToken = texto(dados, "refreshToken");
        refreshValidoAte = instante(texto(dados, "refreshTokenExpiryTime"));
    }

    // ------------------------------------------------------------------ respostas

    private JsonNode arvore(byte[] corpo) {
        try {
            return json.readTree(corpo);
        } catch (JacksonException e) {
            throw new FalhaS360(Tipo.INDISPONIVEL, "Resposta da Solução 360 em formato inesperado", List.of());
        }
    }

    /** Envelope v1 com {@code isSuccess = false}: recusada, com as notificações. */
    private void conferirEnvelope(JsonNode corpo, boolean escrita) {
        if (corpo.isObject()
                && corpo.has("isSuccess")
                && !corpo.path("isSuccess").asBoolean(true)) {
            throw new FalhaS360(
                    Tipo.RECUSADA, mensagem(corpo, "Pedido recusado pela Solução 360"), notificacoes(corpo));
        }
    }

    private FalhaS360 falhaDe(int status, byte[] corpo, boolean escrita) {
        if (status / 100 == 4) {
            JsonNode arvore;
            try {
                arvore = corpo == null || corpo.length == 0 ? json.createObjectNode() : json.readTree(corpo);
            } catch (JacksonException e) {
                arvore = json.createObjectNode();
            }
            return new FalhaS360(
                    Tipo.RECUSADA,
                    mensagem(arvore, "Pedido recusado pela Solução 360 (HTTP " + status + ")"),
                    notificacoes(arvore));
        }
        return new FalhaS360(
                escrita ? Tipo.INCERTA : Tipo.INDISPONIVEL,
                "Solução 360 indisponível (HTTP " + status + ")",
                List.of());
    }

    private static String mensagem(JsonNode corpo, String padrao) {
        String m = texto(corpo, "message");
        if (m == null) {
            m = texto(corpo, "title");
        }
        return m == null ? padrao : limitar(m);
    }

    /** {@code notifications[]} (v1: texto ou {@code {message}}) e {@code errors} (v2: mapa campo → lista). */
    private static List<String> notificacoes(JsonNode corpo) {
        List<String> lista = new ArrayList<>();
        for (JsonNode n : corpo.path("notifications")) {
            String texto =
                    n.isObject() ? Optional.ofNullable(texto(n, "message")).orElse(texto(n, "key")) : n.asString("");
            if (texto != null && !texto.isBlank()) {
                lista.add(limitar(texto));
            }
        }
        JsonNode erros = corpo.path("errors");
        if (erros.isObject()) {
            for (var campo : erros.properties()) {
                for (JsonNode m : campo.getValue()) {
                    lista.add(limitar(campo.getKey() + ": " + m.asString("")));
                }
            }
        }
        return lista.size() > 10 ? lista.subList(0, 10) : lista;
    }

    private static JsonNode dados(JsonNode corpo) {
        JsonNode d = corpo.path("data");
        return d.isMissingNode() || d.isNull() ? corpo : d;
    }

    /** Id na resposta da criação: o próprio valor ou {@code {id}}, dentro ou fora de {@code data}. */
    private static String idDe(JsonNode corpo, String oque) {
        JsonNode d = dados(corpo);
        String id = d.isValueNode() ? d.asString("") : texto(d, "id");
        if (id == null || id.isBlank()) {
            throw new FalhaS360(Tipo.INCERTA, "Criação de " + oque + " sem identificador na resposta", List.of());
        }
        return id;
    }

    private static String texto(JsonNode no, String campo) {
        JsonNode v = no.path(campo);
        if (v.isMissingNode() || v.isNull()) {
            return null;
        }
        String s = v.asString("");
        return s.isBlank() ? null : s;
    }

    private static Integer inteiro(JsonNode no, String campo) {
        JsonNode v = no.path(campo);
        return v.isNumber() ? Integer.valueOf(v.asInt()) : null;
    }

    private static BigDecimal decimal(JsonNode no, String campo) {
        JsonNode v = no.path(campo);
        if (v.isNumber()) {
            return v.decimalValue();
        }
        if (v.isString()) {
            try {
                return new BigDecimal(v.asString());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static LocalDate data(JsonNode no, String campo) {
        String s = texto(no, campo);
        if (s == null) {
            return null;
        }
        try {
            return LocalDate.parse(s.length() >= 10 ? s.substring(0, 10) : s);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static Instant instante(String s) {
        if (s == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(s).toInstant();
        } catch (DateTimeParseException e) {
            try {
                return LocalDateTime.parse(s).toInstant(ZoneOffset.UTC);
            } catch (DateTimeParseException e2) {
                return null;
            }
        }
    }

    /** Ids numéricos vão como número; os demais (GUID) como texto (formato a confirmar). */
    private static void id(ObjectNode no, String campo, String valor) {
        if (valor != null && NUMERICO.matcher(valor).matches()) {
            no.put(campo, Long.parseLong(valor));
        } else {
            no.put(campo, valor);
        }
    }

    private static void adicionarId(ArrayNode lista, String valor) {
        if (NUMERICO.matcher(valor).matches()) {
            lista.add(Long.parseLong(valor));
        } else {
            lista.add(valor);
        }
    }

    private String base() {
        String b = p.url().toString();
        return b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
    }

    private static String url(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    /** Rota sem a consulta (que pode levar CPF/CNPJ). */
    private static String semConsulta(String rota) {
        int i = rota.indexOf('?');
        return i < 0 ? rota : rota.substring(0, i);
    }

    private static String limitar(String texto) {
        return texto.length() <= 200 ? texto : texto.substring(0, 199) + "…";
    }
}

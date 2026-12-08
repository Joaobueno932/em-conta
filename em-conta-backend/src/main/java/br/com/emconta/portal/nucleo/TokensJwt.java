package br.com.emconta.portal.nucleo;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Token de acesso da API do cliente: JWT HS256 assinado com a chave do ambiente. O {@code kid} identifica a chave
 * (prefixo do SHA-256 dela), e a validação aceita a atual e a anterior, o que permite trocar a chave sem derrubar
 * quem está com um token válido. Sem dados pessoais no token: só o id da conta ({@code sub}), o associado ativo
 * ({@code ass}, ausente enquanto a pessoa não escolheu) e o papel nele ({@code pap}).
 */
@Component
public class TokensJwt {

    static final String EMISSOR = "em-conta/cliente";

    private record Chave(String id, byte[] segredo) {}

    private final List<Chave> chaves;
    private final PortalProperties propriedades;
    private final JsonMapper json;
    private final Clock clock;

    TokensJwt(PortalProperties propriedades, JsonMapper json, Clock clock) {
        this.propriedades = propriedades;
        this.json = json;
        this.clock = clock;
        List<Chave> lista = new ArrayList<>();
        lista.add(chave(propriedades.jwtChave()));
        if (propriedades.jwtChaveAnterior() != null
                && !propriedades.jwtChaveAnterior().isBlank()) {
            lista.add(chave(propriedades.jwtChaveAnterior()));
        }
        this.chaves = List.copyOf(lista);
    }

    /** Conteúdo validado do token. */
    public record Conteudo(long contaId, Long associadoId, String papel, Instant expiraEm) {}

    public record Emitido(String token, Instant expiraEm) {}

    public Emitido emitir(long contaId, Long associadoId, String papel) {
        Instant agora = clock.instant();
        Instant expira = agora.plus(propriedades.acessoValidade());
        Map<String, Object> cabecalho = new LinkedHashMap<>();
        cabecalho.put("alg", "HS256");
        cabecalho.put("typ", "JWT");
        cabecalho.put("kid", chaves.getFirst().id());
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("iss", EMISSOR);
        corpo.put("sub", Long.toString(contaId));
        if (associadoId != null) {
            corpo.put("ass", associadoId);
            corpo.put("pap", papel);
        }
        corpo.put("iat", agora.getEpochSecond());
        corpo.put("exp", expira.getEpochSecond());
        corpo.put("jti", UUID.randomUUID().toString());
        String dados = b64(json.writeValueAsBytes(cabecalho)) + "." + b64(json.writeValueAsBytes(corpo));
        return new Emitido(dados + "." + b64(assinar(chaves.getFirst().segredo(), dados)), expira);
    }

    /** Valida assinatura (chave atual ou anterior), emissor e validade. Vazio se qualquer coisa não confere. */
    public Optional<Conteudo> validar(String token) {
        if (token == null || token.length() > 2048) {
            return Optional.empty();
        }
        String[] partes = token.split("\\.", -1);
        if (partes.length != 3) {
            return Optional.empty();
        }
        try {
            JsonNode cabecalho = json.readTree(Base64.getUrlDecoder().decode(partes[0]));
            if (!"HS256".equals(texto(cabecalho, "alg"))) {
                return Optional.empty(); // nunca "none" nem algoritmo trocado
            }
            String kid = texto(cabecalho, "kid");
            Optional<Chave> chave =
                    chaves.stream().filter(c -> c.id().equals(kid)).findFirst();
            if (chave.isEmpty()) {
                return Optional.empty();
            }
            byte[] esperada = assinar(chave.get().segredo(), partes[0] + "." + partes[1]);
            if (!MessageDigest.isEqual(esperada, Base64.getUrlDecoder().decode(partes[2]))) {
                return Optional.empty();
            }
            JsonNode corpo = json.readTree(Base64.getUrlDecoder().decode(partes[1]));
            if (!EMISSOR.equals(texto(corpo, "iss")) || !corpo.path("exp").isNumber()) {
                return Optional.empty();
            }
            Instant expira = Instant.ofEpochSecond(corpo.path("exp").asLong());
            if (!clock.instant().isBefore(expira)) {
                return Optional.empty();
            }
            Long associado = corpo.path("ass").isNumber() ? corpo.path("ass").asLong() : null;
            return Optional.of(new Conteudo(
                    Long.parseLong(texto(corpo, "sub")),
                    associado,
                    associado == null ? null : texto(corpo, "pap"),
                    expira));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static String texto(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        return valor.isString() ? valor.asString() : null;
    }

    private static Chave chave(String segredo) {
        byte[] bytes = segredo.getBytes(StandardCharsets.UTF_8);
        try {
            String id = HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
                    .substring(0, 12);
            return new Chave(id, bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] assinar(byte[] segredo, String dados) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredo, "HmacSHA256"));
            return mac.doFinal(dados.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

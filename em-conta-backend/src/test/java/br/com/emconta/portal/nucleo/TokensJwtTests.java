package br.com.emconta.portal.nucleo;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Token de acesso da API do cliente: assinatura, validade, rotação de chave e recusa de adulterações. */
class TokensJwtTests {

    private static final String ATUAL = "chave-atual-do-jwt-do-cliente-com-32-ou-mais";
    private static final String ANTIGA = "chave-antiga-do-jwt-do-cliente-com-32-ou-mais";
    private static final Instant AGORA = Instant.parse("2026-12-07T12:00:00Z");

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void emiteEValidaSemDadoPessoal() {
        TokensJwt tokens = tokens(ATUAL, null, AGORA);
        String token = tokens.emitir(7, 42L, "REPRESENTANTE").token();
        TokensJwt.Conteudo conteudo = tokens.validar(token).orElseThrow();
        assertThat(conteudo.contaId()).isEqualTo(7);
        assertThat(conteudo.associadoId()).isEqualTo(42L);
        assertThat(conteudo.papel()).isEqualTo("REPRESENTANTE");
        String corpo = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat(corpo).doesNotContain("@").contains("\"sub\":\"7\"");
    }

    @Test
    void semAssociadoAteAPessoaEscolher() {
        TokensJwt tokens = tokens(ATUAL, null, AGORA);
        TokensJwt.Conteudo conteudo =
                tokens.validar(tokens.emitir(7, null, null).token()).orElseThrow();
        assertThat(conteudo.associadoId()).isNull();
    }

    @Test
    void rotacaoAceitaAChaveAnteriorAteSerRetirada() {
        String emitidoComAntiga =
                tokens(ANTIGA, null, AGORA).emitir(7, 42L, "MEMBRO").token();
        assertThat(tokens(ATUAL, ANTIGA, AGORA).validar(emitidoComAntiga)).isPresent();
        assertThat(tokens(ATUAL, null, AGORA).validar(emitidoComAntiga)).isEmpty();
        // Depois da troca, os tokens novos saem com a chave atual.
        String novo = tokens(ATUAL, ANTIGA, AGORA).emitir(7, 42L, "MEMBRO").token();
        assertThat(tokens(ATUAL, null, AGORA).validar(novo)).isPresent();
    }

    @Test
    void recusaExpiradoAdulteradoEAlgoritmoTrocado() {
        TokensJwt emissor = tokens(ATUAL, null, AGORA);
        String token = emissor.emitir(7, 42L, "MEMBRO").token();
        assertThat(tokens(ATUAL, null, AGORA.plus(Duration.ofMinutes(11))).validar(token))
                .isEmpty();

        String[] partes = token.split("\\.");
        String outroCorpo = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8)
                        .replace("\"ass\":42", "\"ass\":43")
                        .getBytes(StandardCharsets.UTF_8));
        assertThat(emissor.validar(partes[0] + "." + outroCorpo + "." + partes[2]))
                .isEmpty();

        String semAssinatura = Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8))
                + "." + partes[1] + ".";
        assertThat(emissor.validar(semAssinatura)).isEmpty();
        assertThat(emissor.validar("lixo")).isEmpty();
        assertThat(emissor.validar(null)).isEqualTo(Optional.empty());
    }

    private TokensJwt tokens(String chave, String anterior, Instant agora) {
        PortalProperties propriedades = new PortalProperties(
                chave,
                anterior,
                Duration.ofMinutes(10),
                Duration.ofDays(30),
                Duration.ofMinutes(10),
                3,
                Duration.ofDays(7),
                Duration.ofMinutes(30),
                null,
                new PortalProperties.Requisicoes(120, 300));
        return new TokensJwt(propriedades, json, Clock.fixed(agora, ZoneOffset.UTC));
    }
}

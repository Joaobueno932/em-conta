package br.com.emconta.portal.nucleo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Limite de requisições em memória: estoura na capacidade por minuto e informa a espera; chaves independentes. */
class LimiteRequisicoesMemoriaTests {

    @Test
    void estouraNoLimiteComTempoDeEsperaEChavesSaoIndependentes() {
        LimiteRequisicoes limite = new LimiteRequisicoesMemoria();
        for (int i = 0; i < 5; i++) {
            assertThat(limite.consumir("conta:1", 5)).isEmpty();
        }
        Optional<Duration> espera = limite.consumir("conta:1", 5);
        assertThat(espera).isPresent();
        assertThat(espera.get()).isGreaterThanOrEqualTo(Duration.ofSeconds(1));
        assertThat(limite.consumir("conta:2", 5)).isEmpty();
    }
}

package br.com.emconta.acesso.sessao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.config.AcessoProperties;
import br.com.emconta.acesso.config.AcessoProperties.Regra;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * O bloqueio gravado no MySQL é lido de volta: durante o bloqueio, a espera informada é o que falta até a data
 * gravada (não um bloqueio novo a cada tentativa), e só depois dessa data a conta volta a tentar.
 */
class LimitadorTentativasBloqueioIntegrationTests extends ApiIntegracao {

    @Autowired
    AcessoProperties properties;

    @Autowired
    PlatformTransactionManager transacoes;

    @Test
    void bloqueiaRespeitaADataGravadaESoLiberaDepoisDela() {
        RelogioAjustavel relogio = new RelogioAjustavel(Instant.parse("2026-12-08T12:00:00Z"));
        LimitadorTentativas limitador = new LimitadorTentativas(jdbc, relogio, properties, transacoes);
        Regra regra = properties.limites().regra(TipoLimite.LOGIN_CONTA);
        String conta = "bloqueio-" + UUID.randomUUID() + "@teste.emconta.local";

        for (int i = 0; i < regra.maximo(); i++) {
            assertThat(limitador.consumir(TipoLimite.LOGIN_CONTA, conta)).isEmpty();
        }
        assertThat(limitador.consumir(TipoLimite.LOGIN_CONTA, conta)).contains(regra.bloqueio());
        Instant bloqueadoAte = relogio.instant().plus(regra.bloqueio());

        // No meio do bloqueio (e, se a janela for menor, já depois dela): a espera é o que falta até a data
        // gravada. Antes da correção, cada tentativa aqui gravava um bloqueio novo e inteiro.
        relogio.avancar(regra.bloqueio().dividedBy(2));
        Optional<Duration> espera = limitador.consumir(TipoLimite.LOGIN_CONTA, conta);
        assertThat(espera).contains(Duration.between(relogio.instant(), bloqueadoAte));
        assertThat(espera.get()).isLessThan(regra.bloqueio());

        // Um instante antes da data gravada ainda está bloqueado.
        relogio.definir(bloqueadoAte.minusSeconds(1));
        assertThat(limitador.consumir(TipoLimite.LOGIN_CONTA, conta)).contains(Duration.ofSeconds(1));

        // Depois da data gravada (e da janela), libera.
        relogio.definir(bloqueadoAte.plus(regra.janela()).plusSeconds(1));
        assertThat(limitador.consumir(TipoLimite.LOGIN_CONTA, conta)).isEmpty();
    }

    @Test
    void leDataComoLocalDateTimeOuTimestamp() {
        Instant esperado = Instant.parse("2026-12-08T12:00:00Z");
        assertThat(LimitadorTentativas.instante(java.time.LocalDateTime.ofInstant(esperado, ZoneOffset.UTC)))
                .isEqualTo(esperado);
        assertThat(LimitadorTentativas.instante(java.sql.Timestamp.from(esperado)))
                .isEqualTo(esperado);
        assertThat(LimitadorTentativas.instante(null)).isNull();
    }

    static final class RelogioAjustavel extends Clock {
        private Instant agora;

        RelogioAjustavel(Instant agora) {
            this.agora = agora;
        }

        void avancar(Duration d) {
            agora = agora.plus(d);
        }

        void definir(Instant instante) {
            agora = instante;
        }

        @Override
        public Instant instant() {
            return agora;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}

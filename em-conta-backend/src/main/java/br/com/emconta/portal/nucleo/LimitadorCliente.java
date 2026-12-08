package br.com.emconta.portal.nucleo;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Limite de tentativas da API do cliente em janela fixa, com bloqueio temporário, persistido no MySQL (mesmo
 * desenho do acesso interno): cada tentativa conta antes da operação, em transação própria, e o upsert trava a
 * linha da chave. A chave é o SHA-256 de tipo+valor: nenhum documento, e-mail ou IP fica em claro.
 */
@Component
public class LimitadorCliente {

    /** Regras (máximo na janela, janela e bloqueio) — as mesmas do login, conforme decisão de 07/12/2026. */
    public enum Tipo {
        LOGIN_PESSOA(5, Duration.ofMinutes(15), Duration.ofMinutes(15)),
        LOGIN_IP(20, Duration.ofMinutes(15), Duration.ofMinutes(15)),
        CODIGO_PESSOA(5, Duration.ofMinutes(15), Duration.ofMinutes(15)),
        AUTOCADASTRO_DOCUMENTO(5, Duration.ofMinutes(15), Duration.ofMinutes(15)),
        AUTOCADASTRO_IP(20, Duration.ofMinutes(15), Duration.ofMinutes(15)),
        CONVITE_IP(30, Duration.ofMinutes(15), Duration.ofMinutes(15));

        final int maximo;
        final Duration janela;
        final Duration bloqueio;

        Tipo(int maximo, Duration janela, Duration bloqueio) {
            this.maximo = maximo;
            this.janela = janela;
            this.bloqueio = bloqueio;
        }
    }

    private static final String UPSERT = "insert into cliente_limite_tentativa (tipo, chave, tentativas, janela_inicio)"
            + " values (:tipo, :chave, 1, :agora) on duplicate key update"
            + " tentativas = if(janela_inicio < :inicioJanela, 1, tentativas + 1),"
            + " janela_inicio = if(janela_inicio < :inicioJanela, :agora, janela_inicio)";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final TransactionTemplate novaTransacao;

    LimitadorCliente(JdbcClient jdbc, Clock clock, PlatformTransactionManager transacoes) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.novaTransacao = new TransactionTemplate(transacoes);
        this.novaTransacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Conta uma tentativa; bloqueado (ou passou do limite agora) lança 429 com o tempo de espera. */
    public void consumir(Tipo tipo, String valor) {
        String chave = Segredos.sha256(tipo.name() + ":" + valor);
        Instant agora = clock.instant();
        Duration espera = novaTransacao.execute(status -> {
            jdbc.sql(UPSERT)
                    .param("tipo", tipo.name())
                    .param("chave", chave)
                    .param("agora", Timestamp.from(agora))
                    .param("inicioJanela", Timestamp.from(agora.minus(tipo.janela)))
                    .update();
            Map<String, Object> linha = jdbc.sql("select tentativas, bloqueado_ate from cliente_limite_tentativa"
                            + " where tipo = :tipo and chave = :chave")
                    .param("tipo", tipo.name())
                    .param("chave", chave)
                    .query()
                    .singleRow();
            Instant bloqueadoAte = Instantes.de(linha.get("bloqueado_ate"));
            if (bloqueadoAte != null && bloqueadoAte.isAfter(agora)) {
                return Duration.between(agora, bloqueadoAte);
            }
            if (((Number) linha.get("tentativas")).intValue() > tipo.maximo) {
                jdbc.sql(
                                "update cliente_limite_tentativa set bloqueado_ate = :ate where tipo = :tipo and chave = :chave")
                        .param("ate", Timestamp.from(agora.plus(tipo.bloqueio)))
                        .param("tipo", tipo.name())
                        .param("chave", chave)
                        .update();
                return tipo.bloqueio;
            }
            return null;
        });
        if (espera != null) {
            throw FalhaCliente.muitasTentativas(espera);
        }
    }

    /** Zera o contador (ex.: login certo da pessoa). */
    public void limpar(Tipo tipo, String valor) {
        jdbc.sql("delete from cliente_limite_tentativa where tipo = :tipo and chave = :chave")
                .param("tipo", tipo.name())
                .param("chave", Segredos.sha256(tipo.name() + ":" + valor))
                .update();
    }
}

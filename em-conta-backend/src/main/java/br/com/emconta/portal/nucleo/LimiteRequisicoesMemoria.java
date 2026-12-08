package br.com.emconta.portal.nucleo;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Limite de requisições em memória (Bucket4j): um balde por chave, com a capacidade por minuto reabastecida aos
 * poucos. As chaves já chegam como hash (nunca IP ou id em claro). Para não crescer sem limite, o mapa é
 * esvaziado quando passa de {@link #MAXIMO_CHAVES} — perder os contadores só reinicia as janelas.
 */
@Component
class LimiteRequisicoesMemoria implements LimiteRequisicoes {

    static final int MAXIMO_CHAVES = 50_000;

    private final Map<String, Bucket> baldes = new ConcurrentHashMap<>();

    @Override
    public Optional<Duration> consumir(String chave, int porMinuto) {
        if (baldes.size() > MAXIMO_CHAVES) {
            baldes.clear();
        }
        Bucket balde = baldes.computeIfAbsent(
                chave + ":" + porMinuto,
                c -> Bucket.builder()
                        .addLimit(Bandwidth.builder()
                                .capacity(porMinuto)
                                .refillGreedy(porMinuto, Duration.ofMinutes(1))
                                .build())
                        .build());
        ConsumptionProbe resultado = balde.tryConsumeAndReturnRemaining(1);
        if (resultado.isConsumed()) {
            return Optional.empty();
        }
        return Optional.of(Duration.ofNanos(Math.max(resultado.getNanosToWaitForRefill(), 1_000_000_000L)));
    }
}

package br.com.emconta.portal.nucleo;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** Converte o valor de uma coluna DATETIME (gravada em UTC) lida por {@code listOfRows} em {@link Instant}. */
final class Instantes {

    private Instantes() {}

    static Instant de(Object valor) {
        return switch (valor) {
            case null -> null;
            case Timestamp ts -> ts.toInstant();
            case LocalDateTime ldt -> ldt.toInstant(ZoneOffset.UTC);
            case Instant i -> i;
            default -> throw new IllegalArgumentException("Tipo de data inesperado: " + valor.getClass());
        };
    }
}

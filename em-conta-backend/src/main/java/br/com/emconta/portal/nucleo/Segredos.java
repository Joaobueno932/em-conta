package br.com.emconta.portal.nucleo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

/** Tokens opacos, códigos numéricos e hashes. Nada daqui é gravado ou registrado em claro. */
public final class Segredos {

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private Segredos() {}

    /** Token opaco de 256 bits, em Base64 URL sem preenchimento. */
    public static String token() {
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Código de 6 dígitos (com zeros à esquerda). */
    public static String codigo() {
        return String.format(Locale.ROOT, "%06d", ALEATORIO.nextInt(1_000_000));
    }

    public static String sha256(String valor) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Comparação em tempo constante de dois hashes hexadecimais. */
    public static boolean iguais(String a, String b) {
        return a != null
                && b != null
                && MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII), b.getBytes(StandardCharsets.US_ASCII));
    }
}

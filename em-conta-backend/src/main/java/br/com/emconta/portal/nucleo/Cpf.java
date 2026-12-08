package br.com.emconta.portal.nucleo;

/** CPF da pessoa da conta: só dígitos, com dígitos verificadores conferidos. */
public final class Cpf {

    private Cpf() {}

    /** Só os dígitos do texto informado (aceita com ou sem pontuação). */
    public static String digitos(String informado) {
        return informado == null ? "" : informado.replaceAll("[^0-9]", "");
    }

    public static boolean valido(String digitos) {
        if (digitos == null
                || !digitos.matches("\\d{11}")
                || digitos.chars().distinct().count() == 1) {
            return false;
        }
        return dv(digitos, 9) == digitos.charAt(9) - '0' && dv(digitos, 10) == digitos.charAt(10) - '0';
    }

    private static int dv(String digitos, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (digitos.charAt(i) - '0') * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}

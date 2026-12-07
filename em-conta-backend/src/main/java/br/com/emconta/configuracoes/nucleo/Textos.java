package br.com.emconta.configuracoes.nucleo;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Limpeza e validação dos campos da empresa. Vazio vira nulo; nenhuma mensagem repete o valor informado. */
final class Textos {

    private static final Pattern ESPACOS = Pattern.compile("\\s+");
    private static final Pattern CONTROLE = Pattern.compile("\\p{Cntrl}");
    private static final Pattern NAO_DIGITO = Pattern.compile("\\D");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final Set<String> UFS = Set.of(
            "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA", "PB", "PR", "PE", "PI",
            "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO");

    private Textos() {}

    static String limpar(String valor) {
        if (valor == null) {
            return null;
        }
        String limpo = ESPACOS.matcher(CONTROLE.matcher(valor).replaceAll(" "))
                .replaceAll(" ")
                .strip();
        return limpo.isEmpty() ? null : limpo;
    }

    static String opcional(String campo, String valor, int maximo) {
        String limpo = limpar(valor);
        if (limpo != null && limpo.length() > maximo) {
            throw FalhaConfiguracao.campoInvalido(campo, "Use no máximo " + maximo + " caracteres.");
        }
        return limpo;
    }

    static String obrigatorio(String campo, String valor, int maximo, String mensagem) {
        String limpo = opcional(campo, valor, maximo);
        if (limpo == null) {
            throw FalhaConfiguracao.campoInvalido(campo, mensagem);
        }
        return limpo;
    }

    /** Só dígitos; aceita com ou sem pontuação e confere os dígitos verificadores. */
    static String cnpj(String valor) {
        String limpo = limpar(valor);
        if (limpo == null) {
            return null;
        }
        String digitos = NAO_DIGITO.matcher(limpo).replaceAll("");
        if (digitos.length() != 14 || digitos.chars().distinct().count() == 1 || !verificadoresCnpj(digitos)) {
            throw FalhaConfiguracao.campoInvalido("cnpj", "Informe um CNPJ válido.");
        }
        return digitos;
    }

    private static boolean verificadoresCnpj(String d) {
        int[] pesos1 = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int[] pesos2 = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        return digito(d, pesos1) == d.charAt(12) - '0' && digito(d, pesos2) == d.charAt(13) - '0';
    }

    private static int digito(String d, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < pesos.length; i++) {
            soma += (d.charAt(i) - '0') * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    static String email(String valor) {
        String limpo = opcional("email", valor, 320);
        if (limpo != null && !EMAIL.matcher(limpo).matches()) {
            throw FalhaConfiguracao.campoInvalido("email", "Informe um e-mail válido.");
        }
        return limpo == null ? null : limpo.toLowerCase(Locale.ROOT);
    }

    /** DDD e número, 10 ou 11 dígitos, gravado só com os dígitos. */
    static String telefone(String valor) {
        String limpo = limpar(valor);
        if (limpo == null) {
            return null;
        }
        String digitos = NAO_DIGITO.matcher(limpo).replaceAll("");
        if (digitos.length() < 10 || digitos.length() > 11) {
            throw FalhaConfiguracao.campoInvalido("telefone", "Informe o telefone com DDD (10 ou 11 dígitos).");
        }
        return digitos;
    }

    static String cep(String valor) {
        String limpo = limpar(valor);
        if (limpo == null) {
            return null;
        }
        String digitos = NAO_DIGITO.matcher(limpo).replaceAll("");
        if (digitos.length() != 8) {
            throw FalhaConfiguracao.campoInvalido("cep", "Informe o CEP com 8 dígitos.");
        }
        return digitos;
    }

    static String uf(String valor) {
        String limpo = limpar(valor);
        if (limpo == null) {
            return null;
        }
        String maiusculo = limpo.toUpperCase(Locale.ROOT);
        if (!UFS.contains(maiusculo)) {
            throw FalhaConfiguracao.campoInvalido("uf", "Selecione uma UF válida.");
        }
        return maiusculo;
    }
}

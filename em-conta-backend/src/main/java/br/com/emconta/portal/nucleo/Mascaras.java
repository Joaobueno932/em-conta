package br.com.emconta.portal.nucleo;

/**
 * Máscaras dos dados pessoais mostrados como destino do código e usados em logs da API do cliente: o bastante
 * para a pessoa reconhecer o próprio contato, sem revelá-lo a quem não o conhece.
 */
public final class Mascaras {

    private Mascaras() {}

    /** {@code joao.silva@exemplo.com} → {@code j***@e***.com}. */
    public static String email(String email) {
        if (email == null) {
            return null;
        }
        int arroba = email.indexOf('@');
        if (arroba <= 0 || arroba == email.length() - 1) {
            return "***";
        }
        String dominio = email.substring(arroba + 1);
        int ponto = dominio.lastIndexOf('.');
        String sufixo = ponto > 0 ? dominio.substring(ponto) : "";
        return email.charAt(0) + "***@" + dominio.charAt(0) + "***" + sufixo;
    }

    /** Só os dois últimos dígitos: {@code 67999991234} → {@code (**) *****-**34}. */
    public static String telefone(String digitos) {
        if (digitos == null || digitos.length() < 4) {
            return "***";
        }
        return "(**) *****-**" + digitos.substring(digitos.length() - 2);
    }

    /** CPF: {@code ***.456.789-**}. */
    public static String cpf(String digitos) {
        if (digitos == null || digitos.length() != 11) {
            return "***";
        }
        return "***." + digitos.substring(3, 6) + "." + digitos.substring(6, 9) + "-**";
    }

    /** Login (e-mail ou CPF já normalizado). */
    public static String login(String login) {
        if (login == null || login.isEmpty()) {
            return "***";
        }
        return login.contains("@") ? email(login) : cpf(login);
    }

    /** CPF ou CNPJ (canônico): só os dois últimos caracteres. */
    public static String documento(String canonico) {
        if (canonico == null || canonico.length() < 4) {
            return "***";
        }
        String limpo = canonico.replaceAll("[^0-9A-Za-z]", "");
        return "*".repeat(Math.max(0, limpo.length() - 2)) + limpo.substring(limpo.length() - 2);
    }

    /** Token (JWT ou opaco): só os 6 primeiros caracteres, que não identificam nada. */
    public static String token(String token) {
        if (token == null || token.length() < 12) {
            return "***";
        }
        return token.substring(0, 6) + "…";
    }

    /** Linha digitável ou código de barras: só os 4 últimos dígitos. */
    public static String linhaDigitavel(String linha) {
        if (linha == null) {
            return null;
        }
        String digitos = linha.replaceAll("[^0-9]", "");
        return digitos.length() < 8 ? "***" : "****" + digitos.substring(digitos.length() - 4);
    }

    /** Pix copia e cola: só os 4 últimos caracteres (o CRC). */
    public static String pix(String pix) {
        if (pix == null) {
            return null;
        }
        return pix.length() < 12 ? "***" : "…" + pix.substring(pix.length() - 4);
    }
}

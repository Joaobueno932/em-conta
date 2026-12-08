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
}

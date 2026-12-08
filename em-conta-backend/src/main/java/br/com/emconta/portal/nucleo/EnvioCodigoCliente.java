package br.com.emconta.portal.nucleo;

/**
 * Canal que leva ao cliente códigos e convites. Hoje só e-mail ({@link EmailsCliente}): o envio pelo WhatsApp
 * exige um modelo de autenticação aprovado pela Meta, que ainda não existe (decisão provisória M14). Quando
 * existir, entra outra implementação para destinos de telefone, sem mudar quem chama.
 */
public interface EnvioCodigoCliente {

    enum Meio {
        EMAIL,
        WHATSAPP
    }

    /** Se este canal entrega no meio informado. */
    boolean atende(Meio meio);

    boolean enviarCodigo(Meio meio, String destino, String nome, String codigo, String finalidade);

    boolean enviarConvite(String email, String nome, String associado, String link);
}

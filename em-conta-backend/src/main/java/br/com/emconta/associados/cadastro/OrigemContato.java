package br.com.emconta.associados.cadastro;

/** Como o contato chegou à Em Conta. Lista fixa das pranchas (NA-01), mais "Outro" (decisão de 02/12/2026). */
public enum OrigemContato {
    PROSPECCAO_COMERCIAL("Prospecção comercial"),
    WHATSAPP("WhatsApp"),
    LP_NOVO("LP NOVO"),
    INDICACAO("Indicação"),
    OUTRO("Outro");

    private final String rotulo;

    OrigemContato(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

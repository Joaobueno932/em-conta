package br.com.emconta.associados;

/**
 * Modelo comercial do associado (decisão provisória de 07/12/2026: fica no associado, sem valor padrão). Só
 * {@link #ASSOCIACAO} tem regra de cálculo de cobrança definida (DP-11); os demais bloqueiam a emissão.
 */
public enum ModeloComercial {
    ASSOCIACAO("Associação"),
    LOCACAO("Locação"),
    AUTOCONSUMO("Autoconsumo"),
    VAREJO("Varejo");

    private final String rotulo;

    ModeloComercial(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

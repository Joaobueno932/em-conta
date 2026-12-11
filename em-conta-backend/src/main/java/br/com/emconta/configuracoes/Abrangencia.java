package br.com.emconta.configuracoes;

/** Abrangência do feriado: todos contam como dia não útil no calendário da empresa (Campo Grande, MS). */
public enum Abrangencia {
    NACIONAL("Nacional"),
    MS("Estadual (MS)"),
    CAMPO_GRANDE("Municipal (Campo Grande)");

    private final String rotulo;

    Abrangencia(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

package br.com.emconta.associados.cadastro;

/** Estado civil do associado PF, como nas opções do formulário (NA-02). */
public enum EstadoCivil {
    SOLTEIRO("Solteira(o)"),
    CASADO("Casada(o)"),
    DIVORCIADO("Divorciada(o)"),
    VIUVO("Viúva(o)"),
    UNIAO_ESTAVEL("União estável");

    private final String rotulo;

    EstadoCivil(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

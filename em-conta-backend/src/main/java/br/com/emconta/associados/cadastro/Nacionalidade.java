package br.com.emconta.associados.cadastro;

/** Nacionalidade do associado PF, como nas opções do formulário (NA-02). */
public enum Nacionalidade {
    BRASILEIRA("Brasileira"),
    ESTRANGEIRA("Estrangeira");

    private final String rotulo;

    Nacionalidade(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

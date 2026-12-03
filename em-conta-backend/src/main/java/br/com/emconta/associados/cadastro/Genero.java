package br.com.emconta.associados.cadastro;

/** Gênero do associado PF, como nas opções do formulário (NA-02). */
public enum Genero {
    FEMININO("Feminino"),
    MASCULINO("Masculino"),
    OUTRO("Outro"),
    NAO_INFORMADO("Prefiro não informar");

    private final String rotulo;

    Genero(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

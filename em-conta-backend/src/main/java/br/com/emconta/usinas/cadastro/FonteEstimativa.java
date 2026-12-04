package br.com.emconta.usinas.cadastro;

/**
 * Fonte da estimativa de geração (RN-GER-01/02). Hoje só o lançamento manual no cadastro, com autor e instante;
 * monitoramento, inversor, concessionária e arquivo chegam com o módulo de geração.
 */
public enum FonteEstimativa {
    LANCAMENTO_MANUAL("Lançamento manual");

    private final String rotulo;

    FonteEstimativa(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

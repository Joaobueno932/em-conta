package br.com.emconta.associados;

/** Marca de inadimplência/negativação do associado (coluna FINANCEIRO do GDASH). Pode haver mais de uma. */
public enum MarcaNegativacao {
    SCPC("SCPC"),
    PROTESTO("Protesto"),
    COBRANCA_JUDICIAL("Cobrança judicial");

    private final String rotulo;

    MarcaNegativacao(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

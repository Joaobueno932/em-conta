package br.com.emconta.associados.cadastro;

/**
 * Tipos de documento do associado: os que aparecem nas pranchas (AT-11/12, NC-04, RV-D, pendências e AD-01),
 * mais "Outro" (lista aprovada pelo responsável em 04/12/2026). O Termo de Adesão não entra: é gerado e
 * assinado no módulo de contratos.
 */
public enum TipoDocumento {
    IDENTIFICACAO("Documento de identificação com foto", false),
    COMPROVANTE_ENDERECO("Comprovante de endereço", false),
    CONTRATO_SOCIAL("Contrato social", false),
    CARTAO_CNPJ("Cartão CNPJ", false),
    PROCURACAO("Procuração do representante legal", false),
    CONTA_ENERGIA("Conta de energia da UC", true),
    COMPROVANTE_TITULARIDADE_UC("Comprovante de titularidade da UC", true),
    OUTRO("Outro", false);

    private final String rotulo;
    private final boolean aceitaUc;

    TipoDocumento(String rotulo, boolean aceitaUc) {
        this.rotulo = rotulo;
        this.aceitaUc = aceitaUc;
    }

    public String rotulo() {
        return rotulo;
    }

    /** A UC relacionada só se aplica à conta de energia e ao comprovante de titularidade. */
    public boolean aceitaUc() {
        return aceitaUc;
    }
}

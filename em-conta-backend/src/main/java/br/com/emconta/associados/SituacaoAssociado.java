package br.com.emconta.associados;

/**
 * Ciclo do associado (regra de negócio do responsável, 10/12/2026). Antes de assinar o contrato a pessoa é oportunidade
 * no funil, não associado.
 *
 * <ul>
 *   <li>{@link #CADASTRADO}: assinou o contrato; aguardando ativação.
 *   <li>{@link #ATIVO}: recebeu a primeira cobrança da Em Conta (a fatura da Energisa já veio com compensação).
 *   <li>{@link #INATIVO}: saída concluída.
 *   <li>{@link #BENEMERITO}: futuro investidor, cadastrado só para ficar no sistema. Nunca recebe cobrança, não entra no
 *       rateio (vínculo com usina) e não gera comissão.
 * </ul>
 */
public enum SituacaoAssociado {
    CADASTRADO("Aguardando ativação"),
    ATIVO("Ativo"),
    INATIVO("Inativo"),
    BENEMERITO("Benemérito");

    private final String rotulo;

    SituacaoAssociado(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

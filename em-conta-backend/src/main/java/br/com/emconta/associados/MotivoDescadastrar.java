package br.com.emconta.associados;

/** Por que o associado está marcado "Descadastrar" (sai da usina e o rateio notifica a Energisa). */
public enum MotivoDescadastrar {
    /** Pediu o cancelamento e assinou o termo. */
    CANCELAMENTO("Pedido de cancelamento"),
    /** Excluído da usina pela régua de cobrança (inadimplência). */
    INADIMPLENCIA("Inadimplência");

    private final String rotulo;

    MotivoDescadastrar(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}

package br.com.emconta.contratos.assinatura;

/**
 * Sistema externo de assinatura eletrônica. O provedor real ainda não foi contratado (decisão provisória de
 * 06/12/2026): até lá roda o {@link AssinaturaFalsa}. O retorno de cada assinatura chega por
 * {@code Contratos.registrarRetorno} (no falso, pela simulação da API).
 */
public interface AssinaturaEletronica {

    record Pedido(long contratoId, String titulo, byte[] pdf, long signatarioId, String nome, String email) {}

    class Falha extends RuntimeException {
        public Falha(String mensagem) {
            super(mensagem);
        }
    }

    /** Pede a assinatura ao signatário da vez. Devolve o envelope (o mesmo do contrato, quando já existe). */
    String enviar(String envelope, Pedido pedido);

    void lembrar(String envelope, long signatarioId);

    void cancelar(String envelope);

    /** O retorno pode ser simulado pela API (só no adaptador falso). */
    boolean simulacao();
}

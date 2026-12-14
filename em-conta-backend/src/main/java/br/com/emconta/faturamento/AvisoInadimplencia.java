package br.com.emconta.faturamento;

/**
 * Aviso no sistema (sino) de um caso de inadimplência. {@code responsavelId} nulo: o caso está sem responsável e o
 * aviso vai a quem tem {@code inadimplencia:tratar}. Publicado uma vez por evento (não se repete no dia seguinte).
 */
public record AvisoInadimplencia(long casoId, Tipo tipo, String associadoNome, String detalhe, Long responsavelId) {

    public enum Tipo {
        /** Promessa de pagamento com a data vencida e sem pagamento. */
        PROMESSA_VENCIDA,
        /** Parcela do acordo vencida sem o registro "Pagou". */
        PARCELA_VENCIDA,
        /** Passou do prazo de uma coluna de ação: ficou "atrasado na régua". */
        ATRASADO_NA_REGUA,
        /** Retirada de protesto/negativação a 1 dia útil do prazo. */
        RETIRADA_PRAZO,
        /** Retirada de protesto/negativação com o prazo vencido. */
        RETIRADA_VENCIDA
    }
}

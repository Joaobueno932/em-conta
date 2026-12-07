package br.com.emconta.faturamento;

/** Cobrança que passou do vencimento sem pagamento total. {@code geradaPor} é quem a gerou (recebe o aviso). */
public record CobrancaVencida(long cobrancaId, String codigo, long associadoId, long geradaPor) {}

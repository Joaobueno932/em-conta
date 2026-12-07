package br.com.emconta.faturamento;

/** Segunda via registrada: a fatura anterior deixou de ser a vigente da UC e competência. */
public record FaturaSubstituida(long faturaAnteriorId, long faturaNovaId, long ucId, String competencia) {}

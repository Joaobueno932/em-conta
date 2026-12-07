package br.com.emconta.contratos;

/** Um signatário recusou: o contrato fica RECUSADO (publicado na mesma transação). */
public record ContratoRecusado(long contratoId, long associadoId, String documento, long criadoPor) {}

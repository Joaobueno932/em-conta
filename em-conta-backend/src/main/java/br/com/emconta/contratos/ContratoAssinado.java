package br.com.emconta.contratos;

/** Todas as assinaturas concluídas (publicado na mesma transação). {@code tipo}: ADESAO, ADITIVO ou CANCELAMENTO. */
public record ContratoAssinado(long contratoId, long associadoId, String tipo, String documento, long criadoPor) {}

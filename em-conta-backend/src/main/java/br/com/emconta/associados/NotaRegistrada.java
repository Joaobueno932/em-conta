package br.com.emconta.associados;

import java.util.List;

/**
 * Nota registrada num associado, publicada na mesma transação. {@code mencionados} já exclui quem escreveu.
 * Não leva o texto da nota.
 */
public record NotaRegistrada(long notaId, long associadoId, String associado, long autorId, List<Long> mencionados) {}

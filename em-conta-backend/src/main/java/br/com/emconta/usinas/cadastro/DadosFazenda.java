package br.com.emconta.usinas.cadastro;

/** Dados informados para uma fazenda, antes da validação. {@code instituicaoId} é opcional por enquanto. */
public record DadosFazenda(String nome, String cidade, String uf, String observacoes, Long instituicaoId) {}

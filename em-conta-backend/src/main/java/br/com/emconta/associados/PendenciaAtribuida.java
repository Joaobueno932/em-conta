package br.com.emconta.associados;

/**
 * Pendência cadastral atribuída a alguém, publicada na mesma transação. As notificações avisam o responsável
 * (aviso obrigatório). Não leva dado pessoal além do nome do associado.
 */
public record PendenciaAtribuida(
        long pendenciaId, long associadoId, String associado, String descricao, long responsavelId, long autorId) {}

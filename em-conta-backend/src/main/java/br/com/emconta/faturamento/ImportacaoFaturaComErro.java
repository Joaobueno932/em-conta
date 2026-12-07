package br.com.emconta.faturamento;

/**
 * Lote de faturas com arquivos que não viraram importação (falha na leitura ou UC não localizada). Publicado depois
 * do processamento do lote; as notificações avisam quem enviou. Não leva nome de arquivo nem conteúdo.
 */
public record ImportacaoFaturaComErro(long loteId, long autorId, int comErro, int total) {}

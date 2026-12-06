package br.com.emconta.atendimento;

import java.time.Instant;

/**
 * Um atendimento passou a ser de outra pessoa por transferência (não pela fila). Publicado na mesma transação da
 * troca de responsável; os ouvintes de outros módulos o recebem depois do commit.
 *
 * @param atendimentoId o atendimento transferido
 * @param destinoId quem passou a ser responsável
 * @param autorId quem transferiu
 * @param contato nome do contato no WhatsApp (ou o número), para o aviso
 * @param ocorridoEm instante da transferência
 */
public record AtendimentoTransferido(
        long atendimentoId, long destinoId, long autorId, String contato, Instant ocorridoEm) {}

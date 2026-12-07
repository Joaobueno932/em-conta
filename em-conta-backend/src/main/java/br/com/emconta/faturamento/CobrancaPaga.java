package br.com.emconta.faturamento;

import java.math.BigDecimal;

/** Cobrança baixada totalmente na Solução 360 (conciliada pela consulta ou pelo webhook). */
public record CobrancaPaga(long cobrancaId, String codigo, long associadoId, BigDecimal valorPago) {}

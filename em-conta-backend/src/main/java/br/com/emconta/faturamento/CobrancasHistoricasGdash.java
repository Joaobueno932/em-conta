package br.com.emconta.faturamento;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * API pública para gravar cobranças históricas do GDASH (importação). Somente leitura no sistema: ficam fora da tabela
 * de cobranças, então nada da Solução 360, notificação, aviso de vencida, comissão nem a regra de uma cobrança por UC e
 * competência as alcança. Idempotente pelo id da cobrança no GDASH.
 */
public interface CobrancasHistoricasGdash {

    enum Situacao {
        PAGA,
        VENCIDA,
        AGUARDANDO_PAGAMENTO
    }

    record Historica(
            String gdashId,
            String gdashClienteId,
            long associadoId,
            Long ucId,
            YearMonth competencia,
            LocalDate vencimento,
            LocalDate pagamento,
            Situacao situacao,
            String situacaoGdash,
            String codigoBarras,
            BigDecimal valorTotal,
            BigDecimal valorPago,
            BigDecimal multasJuros,
            BigDecimal desconto,
            BigDecimal valorFaturaConcessionaria,
            BigDecimal outrosValoresSpe,
            BigDecimal consumoCompensadoKwh,
            String usinaNome,
            Long usinaId,
            String empresa,
            String transacaoId,
            String url,
            Instant criadaGdashEm,
            Instant atualizadaGdashEm) {}

    enum Acao {
        CRIADA,
        ATUALIZADA,
        SEM_MUDANCA
    }

    /**
     * Resultado da gravação. {@code conflitoBaixaManual}: a cobrança tem baixa manual e a planilha diz que não está
     * paga; a baixa manual prevalece e o caso vai para o relatório.
     */
    record Gravacao(Acao acao, long id, boolean conflitoBaixaManual, List<Mudanca> mudancas) {}

    /** Campo acompanhado na reimportação: o anterior e o novo ficam num evento da cobrança. */
    enum Campo {
        VENCIMENTO("Vencimento"),
        VALOR_TOTAL("Valor total"),
        VALOR_PAGO("Valor pago"),
        SITUACAO("Situação");

        private final String rotulo;

        Campo(String rotulo) {
            this.rotulo = rotulo;
        }

        public String rotulo() {
            return rotulo;
        }
    }

    /** Mudança de um campo acompanhado; valores em texto (data ISO, decimal sem formatação, vazio = sem valor). */
    record Mudanca(Campo campo, String anterior, String novo) {

        /** "Vencimento: 2026-10-01 → 2026-10-05" (sem valor: "(vazio)"). */
        public String descricao() {
            return campo.rotulo() + ": " + vazio(anterior) + " → " + vazio(novo);
        }

        private static String vazio(String v) {
            return v == null || v.isEmpty() ? "(vazio)" : v;
        }
    }

    /** Cria ou atualiza pelo {@code gdashId}; {@code autor} vai para o evento da trilha. */
    Gravacao gravar(long autor, Historica cobranca);
}

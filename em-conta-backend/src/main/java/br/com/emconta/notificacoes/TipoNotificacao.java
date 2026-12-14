package br.com.emconta.notificacoes;

/**
 * Eventos que geram notificação (decisão provisória de 06/12/2026). Os obrigatórios não podem ser desligados nas
 * preferências. A cobrança vencida avisa quem a gerou (M12).
 */
public enum TipoNotificacao {
    ATENDIMENTO_TRANSFERIDO("Atendimento transferido para você", false),
    MENCAO_EM_NOTA("Menção em nota", true),
    PENDENCIA_ATRIBUIDA("Pendência atribuída a você", true),
    CONTRATO_ASSINADO("Contrato assinado", false),
    CONTRATO_RECUSADO("Contrato recusado", false),
    IMPORTACAO_FATURA_COM_ERRO("Importação de fatura com erro", false),
    COBRANCA_VENCIDA("Cobrança vencida", false),
    INADIMPLENCIA_PROMESSA_VENCIDA("Inadimplência: promessa de pagamento vencida", false),
    INADIMPLENCIA_PARCELA_VENCIDA("Inadimplência: parcela do acordo vencida", false),
    INADIMPLENCIA_ATRASADO_NA_REGUA("Inadimplência: caso atrasado na régua", false),
    INADIMPLENCIA_RETIRADA_PRAZO("Inadimplência: prazo da retirada de protesto/negativação", false);

    private final String rotulo;
    private final boolean obrigatoria;

    TipoNotificacao(String rotulo, boolean obrigatoria) {
        this.rotulo = rotulo;
        this.obrigatoria = obrigatoria;
    }

    public String rotulo() {
        return rotulo;
    }

    /** Menção e atribuição: sempre notificam. */
    public boolean obrigatoria() {
        return obrigatoria;
    }
}

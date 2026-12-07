package br.com.emconta.configuracoes;

/**
 * Catálogo dos parâmetros do sistema. O valor vigente fica no banco ({@code parametro_sistema}); título, unidade,
 * limites e a origem na especificação ficam aqui. Valores iniciais: os da Especificação funcional v1.3; quando o
 * documento não define o valor, o parâmetro nasce sem valor e o administrador precisa preenchê-lo.
 */
public enum ParametroSistema {
    LEMBRETE_ASSINATURA_HORAS(
            "Lembrete de assinatura pendente",
            "Horas sem assinatura até registrar e encaminhar lembrete; o contrato continua aguardando assinatura.",
            Unidade.HORAS,
            1,
            720,
            "RN-CON-06",
            "Solicitações de assinatura enviadas depois da alteração; lembretes já agendados não mudam."),
    INADIMPLENCIA_DESCADASTRAMENTO_DIAS(
            "Atraso para iniciar o descadastramento por inadimplência",
            "Inadimplência superior a este número de dias segue a régua de comunicação e o encaminhamento para"
                    + " descadastramento.",
            Unidade.DIAS,
            1,
            365,
            "RN-SAI-01 e RN-SAI-04",
            "Cobranças vencidas depois da alteração; a régua de comunicação ainda depende do módulo de cobrança."),
    PRAZO_DESCADASTRO_DIAS(
            "Prazo para o descadastro na concessionária",
            "Prazo de até este número de dias para acompanhar o descadastro, em dias corridos a partir do"
                    + " vencimento da fatura mais antiga em aberto (decisão provisória de 06/12/2026).",
            Unidade.DIAS,
            1,
            365,
            "RN-SAI-06",
            "Descadastramentos solicitados depois da alteração."),
    INADIMPLENCIA_LIMITACAO_RATEIO_DIAS(
            "Atraso que limita o rateio",
            "Dias de inadimplência a partir dos quais a sugestão de rateio reduz, suspende ou bloqueia aumento. A"
                    + " regra de limitação ainda precisa ser aprovada.",
            Unidade.DIAS,
            1,
            365,
            "RN-RAT-03 e RN-RAT-04 (sem valor no documento)",
            "Sugestões de rateio calculadas depois da alteração.");

    public enum Unidade {
        HORAS,
        DIAS
    }

    private final String titulo;
    private final String descricao;
    private final Unidade unidade;
    private final int minimo;
    private final int maximo;
    private final String origem;
    private final String alcance;

    ParametroSistema(
            String titulo, String descricao, Unidade unidade, int minimo, int maximo, String origem, String alcance) {
        this.titulo = titulo;
        this.descricao = descricao;
        this.unidade = unidade;
        this.minimo = minimo;
        this.maximo = maximo;
        this.origem = origem;
        this.alcance = alcance;
    }

    public String titulo() {
        return titulo;
    }

    public String descricao() {
        return descricao;
    }

    public Unidade unidade() {
        return unidade;
    }

    public int minimo() {
        return minimo;
    }

    public int maximo() {
        return maximo;
    }

    public String origem() {
        return origem;
    }

    public String alcance() {
        return alcance;
    }
}

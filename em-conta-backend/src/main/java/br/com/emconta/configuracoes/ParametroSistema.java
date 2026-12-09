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
            "Sugestões de rateio calculadas depois da alteração."),
    COBRANCA_DESCONTO_PERCENTUAL(
            "Desconto padrão da cobrança",
            "Percentual de desconto sobre a energia compensada no modelo Associação: valor = kWh compensado ×"
                    + " tarifa × (1 − desconto). Sem valor, nenhuma cobrança é emitida.",
            Unidade.PERCENTUAL,
            0,
            100,
            "DP-11 (decisão provisória de 07/12/2026; o documento não dá valor)",
            "Cobranças calculadas depois da alteração; as já emitidas mantêm o desconto gravado."),
    COBRANCA_DIA_VENCIMENTO(
            "Dia de vencimento da cobrança",
            "Dia do mês seguinte à competência sugerido como vencimento na geração; pode ser alterado em cada"
                    + " cobrança. Sem valor, a geração pede o vencimento.",
            Unidade.DIA_DO_MES,
            1,
            28,
            "GC (vencimento sugerido; decisão provisória de 07/12/2026, o documento não dá valor)",
            "Cobranças geradas depois da alteração."),
    COMISSAO_PERCENTUAL(
            "Percentual da comissão do vendedor",
            "Percentual sobre o principal recebido (sem juros e multa) da primeira cobrança paga do associado. Sem"
                    + " valor, nenhuma comissão é apurada: as previstas ficam aguardando.",
            Unidade.PERCENTUAL,
            0,
            100,
            "M13 (decisão do responsável de 09/12/2026; o documento não dá valor)",
            "Comissões apuradas depois da alteração; as já apuradas mantêm o percentual gravado.");

    public enum Unidade {
        HORAS,
        DIAS,
        PERCENTUAL,
        DIA_DO_MES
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

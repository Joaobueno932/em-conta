package br.com.emconta.faturamento.inadimplencia;

/**
 * Colunas do quadro de inadimplência, na ordem da régua. As sete primeiras seguem os dias desde o vencimento mais
 * antigo em aberto (D+n, dias corridos); "Em acordo" e "Prescrito" ficam fora da régua.
 */
public enum Coluna {
    EM_COBRANCA(1, "Em cobrança", 0, false),
    AVISO_PROTESTO(2, "Aviso de protesto", 40, false),
    PROTESTADO(3, "Protestado", 45, true),
    AVISO_NEGATIVACAO(4, "Aviso de negativação/rescisão", 55, false),
    NEGATIVADO(5, "Negativado e excluído da usina", 60, true),
    AVISO_JUDICIAL(6, "Aviso de judicialização", 150, false),
    COBRANCA_JUDICIAL(7, "Cobrança judicial", 180, true),
    EM_ACORDO(8, "Em acordo", -1, true),
    PRESCRITO(9, "Prescrito", Regua.DIAS_PRESCRICAO, false);

    private final int ordem;
    private final String rotulo;
    private final int aPartirDe;
    private final boolean acao;

    Coluna(int ordem, String rotulo, int aPartirDe, boolean acao) {
        this.ordem = ordem;
        this.rotulo = rotulo;
        this.aPartirDe = aPartirDe;
        this.acao = acao;
    }

    public int ordem() {
        return ordem;
    }

    public String rotulo() {
        return rotulo;
    }

    /** Primeiro dia (D+n) da coluna na régua; -1 fora da régua. */
    int aPartirDe() {
        return aPartirDe;
    }

    /** Coluna de ação: entrar nela (avançando) exige registrar a ação (protesto, negativação, ajuizamento, acordo). */
    public boolean acao() {
        return acao;
    }

    /** Colunas 1 a 7: seguem os dias e podem ficar "atrasadas na régua". */
    public boolean regua() {
        return ordem <= 7;
    }

    /** Colunas 1 a 6: entram na cobrança diária ("Contatar hoje"). */
    public boolean cobrancaDiaria() {
        return ordem <= 6;
    }
}

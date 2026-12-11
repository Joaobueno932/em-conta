package br.com.emconta.faturamento.inadimplencia;

import br.com.emconta.associados.MarcaNegativacao;
import java.util.Collection;

/**
 * Régua de cobrança da Em Conta, em dias corridos desde o vencimento mais antigo em aberto do associado (D+n):
 * aviso de protesto em D+40, protesto em D+45, aviso de negativação e rescisão em D+55, negativação e exclusão da
 * usina em D+60, aviso de judicialização em D+150, cobrança judicial em D+180 e prescrição em 5 anos (1.825 dias).
 */
public final class Regua {

    public static final int DIAS_PRESCRICAO = 1_825;

    private Regua() {}

    /** Coluna sugerida pelos dias (inclusive Prescrito, que só é sugerido: mover exige confirmação). */
    public static Coluna sugerida(long dias) {
        Coluna sugerida = Coluna.EM_COBRANCA;
        for (Coluna c : Coluna.values()) {
            if (c.aPartirDe() >= 0 && dias >= c.aPartirDe() && c.ordem() > sugerida.ordem()) {
                sugerida = c;
            }
        }
        return sugerida;
    }

    /**
     * Coluna de entrada de um caso novo: a da marca de negativação mais avançada (SCPC → Negativado, protesto →
     * Protestado, cobrança judicial → Cobrança judicial); sem marca, {@link #avisoPelosDias}.
     */
    public static Coluna entrada(Collection<MarcaNegativacao> marcas, long dias) {
        Coluna pelaMarca = null;
        for (MarcaNegativacao m : marcas) {
            Coluna c = switch (m) {
                case SCPC -> Coluna.NEGATIVADO;
                case PROTESTO -> Coluna.PROTESTADO;
                case COBRANCA_JUDICIAL -> Coluna.COBRANCA_JUDICIAL;
            };
            if (pelaMarca == null || c.ordem() > pelaMarca.ordem()) {
                pelaMarca = c;
            }
        }
        if (pelaMarca != null) {
            return pelaMarca;
        }
        return avisoPelosDias(dias);
    }

    /**
     * Entrada sem marca: a coluna sem ação (régua de cobrança ou aviso) mais avançada que os dias permitem. Nunca
     * uma coluna de ação nem Prescrito: a coluna mostra o que foi feito; o selo "atrasado na régua" mostra a ação
     * que falta.
     */
    public static Coluna avisoPelosDias(long dias) {
        Coluna aviso = Coluna.EM_COBRANCA;
        for (Coluna c : Coluna.values()) {
            if (c.regua() && !c.acao() && dias >= c.aPartirDe() && c.ordem() > aviso.ordem()) {
                aviso = c;
            }
        }
        return aviso;
    }

    /** O caso está numa coluna da régua anterior à sugerida pelos dias. */
    public static boolean atrasado(Coluna atual, long dias) {
        return atual.regua() && sugerida(dias).ordem() > atual.ordem();
    }
}

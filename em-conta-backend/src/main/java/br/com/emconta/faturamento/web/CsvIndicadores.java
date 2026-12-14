package br.com.emconta.faturamento.web;

import br.com.emconta.faturamento.inadimplencia.IndicadoresInadimplencia;
import br.com.emconta.faturamento.inadimplencia.IndicadoresInadimplencia.Meta;
import br.com.emconta.faturamento.inadimplencia.IndicadoresInadimplencia.Valor;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * CSV dos indicadores de inadimplência (separador ";"): uma linha por valor, com o indicador, a dimensão, a medida, o
 * valor, o período, a fórmula, a fonte, os filtros e a atualização (RN-BI-02). Textos que começam com =, +, - ou @
 * vão com apóstrofo.
 */
final class CsvIndicadores {

    private CsvIndicadores() {}

    static String csv(IndicadoresInadimplencia.Indicadores i, Map<Long, String> nomes) {
        StringBuilder s =
                new StringBuilder("indicador;dimensao;medida;valor;de;ate;formula;fonte;filtros;atualizado_em\n");
        var c = i.carteira();
        for (Valor v : c.porColuna()) {
            linha(s, c.meta(), "Coluna: " + v.rotulo(), "casos", v.quantidade());
            linha(s, c.meta(), "Coluna: " + v.rotulo(), "valor", v.valor());
        }
        for (Valor v : c.porFaixa()) {
            linha(s, c.meta(), "Faixa: " + v.rotulo(), "casos", v.quantidade());
            linha(s, c.meta(), "Faixa: " + v.rotulo(), "valor", v.valor());
        }
        linha(s, c.meta(), "Total", "casos", c.casos());
        linha(s, c.meta(), "Total", "valor", c.total());

        var r = i.regularizados();
        linha(s, r.meta(), "", "casos", r.casos());
        linha(s, r.meta(), "", "valor", r.valor());
        linha(s, r.meta(), "", "dias_medios", r.diasMedios());

        var p = i.promessas();
        linha(s, p.meta(), "", "feitas", p.feitas());
        linha(s, p.meta(), "", "cumpridas", p.cumpridas());
        linha(s, p.meta(), "", "descumpridas", p.descumpridas());
        linha(s, p.meta(), "", "pendentes", p.pendentes());
        linha(s, p.meta(), "", "percentual_cumpridas", p.percentualCumpridas());

        var a = i.acordos();
        linha(s, a.meta(), "", "feitos", a.feitos());
        linha(s, a.meta(), "", "valor_acordado", a.valorAcordado());
        linha(s, a.meta(), "", "parcelas_pagas_no_prazo", a.parcelasPagasNoPrazo());
        linha(s, a.meta(), "", "parcelas_pagas_com_atraso", a.parcelasPagasComAtraso());
        linha(s, a.meta(), "", "parcelas_em_atraso", a.parcelasEmAtraso());
        linha(s, a.meta(), "", "valor_recuperado", a.valorRecuperado());

        var ac = i.acoes();
        for (Valor v : ac.porAcao()) {
            linha(s, ac.meta(), "Ação: " + v.rotulo(), "quantidade", v.quantidade());
            linha(s, ac.meta(), "Ação: " + v.rotulo(), "custo", v.valor());
        }
        linha(s, ac.meta(), "Total", "custo", ac.custoTotal());

        var ct = i.contatos();
        valores(s, ct.meta(), "Canal: ", ct.porCanal());
        valores(s, ct.meta(), "Resultado: ", ct.porResultado());
        linha(s, ct.meta(), "Contatar hoje", "previstos", ct.contatarPrevistos());
        linha(s, ct.meta(), "Contatar hoje", "feitos", ct.contatarFeitos());
        linha(s, ct.meta(), "Contatar hoje", "cobertura_percentual", ct.cobertura());

        var rs = i.responsaveis();
        for (var l : rs.linhas()) {
            String quem = l.responsavelId() == null
                    ? "Sem responsável"
                    : nomes.getOrDefault(l.responsavelId(), "#" + l.responsavelId());
            linha(s, rs.meta(), "Responsável: " + quem, "casos", l.casos());
            linha(s, rs.meta(), "Responsável: " + quem, "valor", l.valor());
            linha(s, rs.meta(), "Responsável: " + quem, "regularizados", l.regularizados());
        }

        var rc = i.recuperacao();
        linha(s, rc.meta(), "", "recebido", rc.recebido());
        linha(s, rc.meta(), "", "vencido_inicio", rc.vencidoInicio());
        linha(s, rc.meta(), "", "taxa_percentual", rc.taxa());

        var ev = i.evolucao();
        for (var m : ev.meses()) {
            linha(s, ev.meta(), "Mês: " + m.mes(), "total_vencido", m.totalVencido());
            linha(s, ev.meta(), "Mês: " + m.mes(), "casos_abertos", m.casosAbertos());
            linha(s, ev.meta(), "Mês: " + m.mes(), "recebido", m.recebido());
            linha(s, ev.meta(), "Mês: " + m.mes(), "vencido_inicio", m.vencidoInicio());
            linha(s, ev.meta(), "Mês: " + m.mes(), "taxa_percentual", m.taxa());
        }
        return s.toString();
    }

    private static void valores(StringBuilder s, Meta meta, String prefixo, List<Valor> lista) {
        for (Valor v : lista) {
            linha(s, meta, prefixo + v.rotulo(), "quantidade", v.quantidade());
        }
    }

    private static void linha(StringBuilder s, Meta m, String dimensao, String medida, Object valor) {
        String v = valor == null ? "" : valor instanceof BigDecimal b ? b.toPlainString() : String.valueOf(valor);
        s.append(String.join(
                        ";",
                        celula(m.titulo()),
                        celula(dimensao),
                        medida,
                        v,
                        String.valueOf(m.de()),
                        String.valueOf(m.ate()),
                        celula(m.formula()),
                        celula(m.fonte()),
                        celula(m.filtros()),
                        String.valueOf(m.atualizadoEm())))
                .append('\n');
    }

    private static String celula(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.matches("^[=+\\-@].*") ? "'" + texto : texto;
        return t.contains(";") || t.contains("\"") || t.contains("\n") ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }
}

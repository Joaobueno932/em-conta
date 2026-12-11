package br.com.emconta.configuracoes;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dias úteis da empresa: segunda a sexta, fora os feriados vigentes da tabela de Configurações (nacionais, MS e
 * Campo Grande). Usado pela inadimplência ("Contatar hoje" e prazos como os 5 dias úteis para retirar protesto ou
 * negativação). Datas sem feriado cadastrado contam como úteis: o calendário não supõe feriados que não estão na
 * tabela.
 */
@Component
public class CalendarioDiasUteis {

    /** Limite de segurança para somas e contagens (cerca de 10 anos de dias úteis). */
    static final int MAXIMO_DIAS = 2_600;

    private final JdbcClient jdbc;

    CalendarioDiasUteis(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public boolean diaUtil(LocalDate data) {
        return util(data, feriados(data, data));
    }

    /**
     * O dia útil {@code dias} depois de {@code inicio} (o início não conta). Com {@code dias} = 0, o próprio início se
     * for útil, senão o próximo dia útil.
     */
    @Transactional(readOnly = true)
    public LocalDate somarDiasUteis(LocalDate inicio, int dias) {
        if (dias < 0 || dias > MAXIMO_DIAS) {
            throw new IllegalArgumentException("Quantidade de dias úteis fora do limite: " + dias);
        }
        // Janela folgada: cada semana tem pelo menos 5 dias úteis, menos os feriados.
        Set<LocalDate> feriados = feriados(inicio, inicio.plusDays(dias * 2L + 30));
        LocalDate atual = inicio;
        if (dias == 0) {
            while (!util(atual, feriados)) {
                atual = atual.plusDays(1);
            }
            return atual;
        }
        int contados = 0;
        while (contados < dias) {
            atual = atual.plusDays(1);
            if (util(atual, feriados)) {
                contados++;
            }
        }
        return atual;
    }

    /** Dias úteis depois de {@code de} até {@code ate}, inclusive; zero se {@code ate} não vier depois de {@code de}. */
    @Transactional(readOnly = true)
    public int diasUteisEntre(LocalDate de, LocalDate ate) {
        if (!ate.isAfter(de)) {
            return 0;
        }
        if (ate.isAfter(de.plusDays(MAXIMO_DIAS * 2L))) {
            throw new IllegalArgumentException("Período longo demais para contar dias úteis.");
        }
        Set<LocalDate> feriados = feriados(de, ate);
        int total = 0;
        for (LocalDate d = de.plusDays(1); !d.isAfter(ate); d = d.plusDays(1)) {
            if (util(d, feriados)) {
                total++;
            }
        }
        return total;
    }

    private Set<LocalDate> feriados(LocalDate de, LocalDate ate) {
        return new HashSet<>(
                jdbc.sql("select data from feriado where excluido_em is null and data between :de and :ate")
                        .param("de", de)
                        .param("ate", ate)
                        .query(LocalDate.class)
                        .list());
    }

    private static boolean util(LocalDate data, Set<LocalDate> feriados) {
        DayOfWeek dia = data.getDayOfWeek();
        return dia != DayOfWeek.SATURDAY && dia != DayOfWeek.SUNDAY && !feriados.contains(data);
    }
}

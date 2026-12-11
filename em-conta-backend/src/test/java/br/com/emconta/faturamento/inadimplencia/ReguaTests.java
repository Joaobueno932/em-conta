package br.com.emconta.faturamento.inadimplencia;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.associados.MarcaNegativacao;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Régua de cobrança: coluna sugerida pelos dias corridos, entrada pela marca e colunas da cobrança diária. */
class ReguaTests {

    @Test
    void colunaSugeridaNosLimitesDaRegua() {
        assertThat(Regua.sugerida(1)).isEqualTo(Coluna.EM_COBRANCA);
        assertThat(Regua.sugerida(39)).isEqualTo(Coluna.EM_COBRANCA);
        assertThat(Regua.sugerida(40)).isEqualTo(Coluna.AVISO_PROTESTO);
        assertThat(Regua.sugerida(44)).isEqualTo(Coluna.AVISO_PROTESTO);
        assertThat(Regua.sugerida(45)).isEqualTo(Coluna.PROTESTADO);
        assertThat(Regua.sugerida(55)).isEqualTo(Coluna.AVISO_NEGATIVACAO);
        assertThat(Regua.sugerida(60)).isEqualTo(Coluna.NEGATIVADO);
        assertThat(Regua.sugerida(149)).isEqualTo(Coluna.NEGATIVADO);
        assertThat(Regua.sugerida(150)).isEqualTo(Coluna.AVISO_JUDICIAL);
        assertThat(Regua.sugerida(180)).isEqualTo(Coluna.COBRANCA_JUDICIAL);
        assertThat(Regua.sugerida(1_824)).isEqualTo(Coluna.COBRANCA_JUDICIAL);
        assertThat(Regua.sugerida(1_825)).isEqualTo(Coluna.PRESCRITO);
    }

    @Test
    void entradaPelaMarcaMaisAvancadaOuPelosDiasSemPrescrever() {
        assertThat(Regua.entrada(List.of(MarcaNegativacao.PROTESTO), 3)).isEqualTo(Coluna.PROTESTADO);
        assertThat(Regua.entrada(List.of(MarcaNegativacao.SCPC), 3)).isEqualTo(Coluna.NEGATIVADO);
        assertThat(Regua.entrada(List.of(MarcaNegativacao.PROTESTO, MarcaNegativacao.COBRANCA_JUDICIAL), 3))
                .isEqualTo(Coluna.COBRANCA_JUDICIAL);
        assertThat(Regua.entrada(List.of(), 41)).isEqualTo(Coluna.AVISO_PROTESTO);
        // Sem marca, nunca numa coluna de ação: a de aviso mais avançada que os dias permitem.
        assertThat(Regua.entrada(List.of(), 50)).isEqualTo(Coluna.AVISO_PROTESTO);
        assertThat(Regua.entrada(List.of(), 70)).isEqualTo(Coluna.AVISO_NEGATIVACAO);
        assertThat(Regua.entrada(List.of(), 200)).isEqualTo(Coluna.AVISO_JUDICIAL);
        assertThat(Regua.entrada(List.of(), 2_000)).isEqualTo(Coluna.AVISO_JUDICIAL);
        for (long dias = 0; dias <= 2_000; dias++) {
            assertThat(Regua.entrada(List.of(), dias).acao()).isFalse();
        }
    }

    @Test
    void atrasoNaReguaECobrancaDiaria() {
        assertThat(Regua.atrasado(Coluna.EM_COBRANCA, 42)).isTrue();
        assertThat(Regua.atrasado(Coluna.AVISO_PROTESTO, 42)).isFalse();
        assertThat(Regua.atrasado(Coluna.NEGATIVADO, 42)).isFalse();
        assertThat(Regua.atrasado(Coluna.EM_ACORDO, 400)).isFalse();
        assertThat(Regua.atrasado(Coluna.COBRANCA_JUDICIAL, 1_900)).isTrue();
        assertThat(Coluna.AVISO_JUDICIAL.cobrancaDiaria()).isTrue();
        assertThat(Coluna.COBRANCA_JUDICIAL.cobrancaDiaria()).isFalse();
        assertThat(Coluna.EM_ACORDO.cobrancaDiaria()).isFalse();
        assertThat(Coluna.PRESCRITO.cobrancaDiaria()).isFalse();
    }
}

package br.com.emconta.faturamento.faturas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.emconta.faturamento.faturas.Faturas.Divergencia;
import br.com.emconta.faturamento.faturas.Faturas.Origem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

/** Validação técnica, forma canônica, divergências e origem dos campos da fatura. */
class DadosFaturaTests {

    @Test
    void competenciaEValorSaoEssenciais() {
        assertThatThrownBy(() -> DadosFatura.informados(null, null, null, null, null, null, null))
                .isInstanceOfSatisfying(
                        FalhaFaturas.class, f -> assertThat(f.campos()).containsOnlyKeys("competencia", "valorConta"));
    }

    @Test
    void recusaFormatosInvalidosSemPresumirRegraDeNegocio() {
        assertThatThrownBy(() -> DadosFatura.informados(
                        "09/2026",
                        new BigDecimal("10.001"),
                        LocalDate.of(1990, 1, 1),
                        LocalDate.of(2026, 9, 30),
                        LocalDate.of(2026, 9, 1),
                        new BigDecimal("-1"),
                        new BigDecimal("1.0001")))
                .isInstanceOfSatisfying(
                        FalhaFaturas.class,
                        f -> assertThat(f.campos())
                                .containsOnlyKeys(
                                        "competencia",
                                        "valorConta",
                                        "vencimento",
                                        "leituraFim",
                                        "consumoKwh",
                                        "energiaCompensadaKwh"));
        // Zero é um valor válido (não confundir com "não identificado", que é nulo).
        DadosFatura zero = DadosFatura.informados("2026-09", BigDecimal.ZERO, null, null, null, BigDecimal.ZERO, null);
        assertThat(zero.valorConta()).isEqualByComparingTo("0");
        assertThat(zero.energiaCompensadaKwh()).isNull();
    }

    @Test
    void formaCanonicaIgnoraZerosNaoSignificativos() {
        DadosFatura a = DadosFatura.informados(
                "2026-09", new BigDecimal("412.3"), null, null, null, new BigDecimal("380.000"), null);
        DadosFatura b = DadosFatura.informados(
                "2026-09", new BigDecimal("412.30"), null, null, null, new BigDecimal("380"), null);
        assertThat(a.canonico()).isEqualTo(b.canonico());
        assertThat(a.canonico()).containsEntry("valorConta", "412.30").containsEntry("consumoKwh", "380");
        assertThat(a.divergenciasDe(b)).isEmpty();
        assertThat(DadosFatura.deCanonico(a.canonico()).canonico()).isEqualTo(a.canonico());
    }

    @Test
    void divergenciasListamCadaCampoDiferente() {
        DadosFatura existente = DadosFatura.informados(
                "2026-09", new BigDecimal("412.30"), LocalDate.of(2026, 10, 15), null, null, null, null);
        DadosFatura nova = DadosFatura.informados(
                "2026-09", new BigDecimal("415.10"), null, null, null, null, new BigDecimal("12"));
        assertThat(nova.divergenciasDe(existente))
                .containsExactly(
                        new Divergencia("valorConta", "412.30", "415.10"),
                        new Divergencia("vencimento", "2026-10-15", null),
                        new Divergencia("energiaCompensadaKwh", null, "12"));
    }

    @Test
    void origemDistingueExtraidoCorrigidoInformadoENaoIdentificado() {
        DadosFatura extraidos = new DadosFatura(
                YearMonth.of(2026, 9), new BigDecimal("412.30"), LocalDate.of(2026, 10, 15), null, null, null, null);
        DadosFatura conferidos = DadosFatura.informados(
                "2026-09", new BigDecimal("415.10"), null, null, null, new BigDecimal("380"), null);
        assertThat(conferidos.origemDiante(extraidos))
                .containsEntry("competencia", Origem.EXTRAIDO)
                .containsEntry("valorConta", Origem.CORRIGIDO)
                .containsEntry("vencimento", Origem.CORRIGIDO)
                .containsEntry("consumoKwh", Origem.INFORMADO)
                .containsEntry("energiaCompensadaKwh", Origem.NAO_IDENTIFICADO);
        assertThat(conferidos.origemDiante(DadosFatura.VAZIO))
                .containsEntry("competencia", Origem.INFORMADO)
                .containsEntry("vencimento", Origem.NAO_IDENTIFICADO);
    }
}

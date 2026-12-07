package br.com.emconta.faturamento.faturas;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.faturamento.PdfTeste;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Leitura do layout DANF3E da Energisa MS sobre a réplica anonimizada do exemplo real (outubro/2026, B1,
 * compensação GD I). Os valores esperados são os do exemplo, que não identificam a pessoa.
 */
class LayoutEnergisaMsTests {

    @TempDir
    Path pasta;

    @Test
    void extraiOsCamposDoLayoutComprovado() throws Exception {
        LayoutEnergisaMs.Extracao e = ler(PdfTeste.faturaEnergisa(Map.of())).orElseThrow();

        assertThat(e.numeroUc()).isEqualTo(PdfTeste.UC_PADRAO);
        DadosFatura d = e.dados();
        // "Referência: 08/2026" da página 2 é dos indicadores de qualidade, não a competência.
        assertThat(d.competencia()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(d.valorConta()).isEqualByComparingTo("191.93");
        assertThat(d.vencimento()).isEqualTo(LocalDate.of(2026, 11, 3));
        assertThat(d.leituraInicio()).isEqualTo(LocalDate.of(2026, 9, 21));
        assertThat(d.leituraFim()).isEqualTo(LocalDate.of(2026, 10, 22));
        assertThat(d.consumoKwh()).isEqualByComparingTo("279");
        assertThat(d.energiaCompensadaKwh()).isEqualByComparingTo("229");
        // Preço unitário com tributos do item de consumo (TUSD e TE numa linha só, como no exemplo).
        assertThat(d.tarifaKwh()).isEqualByComparingTo("1.309830");
        assertThat(e.pendencias()).isEmpty();
    }

    @Test
    void ucConfereSoPelaPontuacaoDemonstradaEPreservaZeros() {
        assertThat(LayoutEnergisaMs.mesmaUc("1.234.567.890-12", "123456789012")).isTrue();
        assertThat(LayoutEnergisaMs.mesmaUc("1.234.567.890-12", "1.234.567.890-12"))
                .isTrue();
        assertThat(LayoutEnergisaMs.mesmaUc("1.234.567.890-12", "1234567890-12"))
                .isTrue();
        assertThat(LayoutEnergisaMs.mesmaUc("1.234.567.890-12", "0123456789012"))
                .isFalse();
        assertThat(LayoutEnergisaMs.mesmaUc("0.123.456.789-01", "12345678901")).isFalse();
        assertThat(LayoutEnergisaMs.mesmaUc("0.123.456.789-01", "012345678901")).isTrue();
        // Barra não aparece no exemplo: não é ignorada.
        assertThat(LayoutEnergisaMs.mesmaUc("1.234.567.890-12", "1234567890/12"))
                .isFalse();
    }

    @Test
    void campoDaUcForaDoFormatoComprovadoFicaPendente() throws Exception {
        LayoutEnergisaMs.Extracao e =
                ler(PdfTeste.faturaEnergisa("1234567890/12")).orElseThrow();
        assertThat(e.numeroUc()).isNull();
        assertThat(e.pendencias()).containsKey("numeroUc");
        // Os demais campos continuam sendo lidos.
        assertThat(e.dados().valorConta()).isEqualByComparingTo("191.93");
    }

    @Test
    void fontesDivergentesNoDocumentoDeixamOCampoParaConferencia() throws Exception {
        LayoutEnergisaMs.Extracao e = ler(PdfTeste.faturaEnergisa(
                        Map.of("{VENC_BOLETO}", "04/11/2026", "{TOTAL}", "191,39")))
                .orElseThrow();
        assertThat(e.dados().vencimento()).isNull();
        assertThat(e.dados().valorConta()).isNull();
        assertThat(e.pendencias()).containsKeys("vencimento", "valorConta");
        assertThat(e.pendencias().get("valorConta")).contains("divergentes");
        assertThat(e.dados().competencia()).isEqualTo(YearMonth.of(2026, 10));
    }

    @Test
    void maisDeUmaLinhaDeEnergiaInjetadaNaoESomada() throws Exception {
        LayoutEnergisaMs.Extracao e = ler(PdfTeste.faturaEnergisa(
                        Map.of(),
                        "1\t28.0\t403.0\t4.0\tEnergia Atv Injetada GDI oUC 09/2026 mPT",
                        "1\t194.4\t403.0\t4.0\t12,00"))
                .orElseThrow();
        assertThat(e.dados().energiaCompensadaKwh()).isNull();
        assertThat(e.pendencias()).containsKey("energiaCompensadaKwh");
        assertThat(e.dados().consumoKwh()).isEqualByComparingTo("279");
    }

    @Test
    void consumoSeparadoEmTusdETeSomaOsPrecos() throws Exception {
        // Amostra sintética: o exemplo real traz uma linha só; aqui a mesma energia vem em duas linhas.
        LayoutEnergisaMs.Extracao e = ler(PdfTeste.faturaEnergisa(
                        consumoEmTusdETe("0,612340"),
                        "1	28.0	384.0	4.0	{CONSUMO_TE}",
                        "1	194.4	384.0	4.0	279,00",
                        "1	221.2	384.0	4.0	0,697490"))
                .orElseThrow();
        assertThat(e.dados().tarifaKwh()).isEqualByComparingTo("1.309830");
        assertThat(e.dados().consumoKwh()).isEqualByComparingTo("279");
        assertThat(e.pendencias()).isEmpty();
    }

    @Test
    void tusdETeComQuantidadesDiferentesFicamPendentes() throws Exception {
        LayoutEnergisaMs.Extracao e = ler(PdfTeste.faturaEnergisa(
                        consumoEmTusdETe("1,309830"),
                        "1	28.0	384.0	4.0	{CONSUMO_TE}",
                        "1	194.4	384.0	4.0	280,00",
                        "1	221.2	384.0	4.0	0,697490"))
                .orElseThrow();
        assertThat(e.dados().consumoKwh()).isNull();
        assertThat(e.pendencias()).containsKey("consumoKwh");
    }

    @Test
    void valorComSeparadorDeMilharNaoDemonstradoFicaPendente() throws Exception {
        LayoutEnergisaMs.Extracao e = ler(PdfTeste.faturaEnergisa(
                        Map.of("R$ 191,93", "R$ 1.191,93", "{TOTAL}", "1.191,93")))
                .orElseThrow();
        assertThat(e.dados().valorConta()).isNull();
        assertThat(e.pendencias().get("valorConta")).contains("Formato não reconhecido");
    }

    @Test
    void documentoForaDoLayoutNaoEReconhecido() throws Exception {
        assertThat(ler(PdfTeste.comTexto("Unidade consumidora 1.234.567.890-12", "Outubro / 2026")))
                .isEmpty();
    }

    /**
     * Trocas que renomeiam a linha de consumo do exemplo para TUSD (com o preço dado) e criam a linha TE a
     * partir do marcador. A ordem importa: as trocas também valem para os segmentos extras.
     */
    private static Map<String, String> consumoEmTusdETe(String precoTusd) {
        Map<String, String> trocas = new java.util.LinkedHashMap<>();
        trocas.put("Consumo em kWh", "Consumo em kWh TUSD");
        trocas.put("{CONSUMO_TE}", "Consumo em kWh TE");
        trocas.put("1,309830", precoTusd);
        return trocas;
    }

    private java.util.Optional<LayoutEnergisaMs.Extracao> ler(byte[] pdf) throws IOException, LeituraPdf.Invalido {
        Path arquivo = Files.createTempFile(pasta, "fatura-", ".pdf");
        Files.write(arquivo, pdf);
        return LayoutEnergisaMs.ler(LeituraPdf.ler(arquivo, 5).segmentos());
    }
}

package br.com.emconta.usinas.cadastro;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.emconta.usinas.cadastro.ComplementoUsina.EnergiaMes;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Regras da usina e do complemento que não dependem do banco. */
class UsinaTests {

    private static final Instant AGORA = Instant.parse("2026-12-04T12:00:00Z");

    private static DadosUsina dados(Long fazendaId, Long instituicaoId) {
        return new DadosUsina("Usina Teste", fazendaId, null, null, null, null, null, instituicaoId);
    }

    private static ComplementoUsina complemento(BigDecimal latitude, BigDecimal longitude, BigDecimal potencia) {
        return new ComplementoUsina(null, latitude, longitude, potencia, null, null, null, List.of(), List.of());
    }

    @Test
    void fazendaEInstituicaoJuntasSaoRecusadasCom422() {
        assertThatThrownBy(() -> Usina.nova(dados(1L, 2L), ComplementoUsina.VAZIO, 1, AGORA))
                .isInstanceOfSatisfying(FalhaUsinas.class, f -> {
                    assertThat(f.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
                    assertThat(f.codigo()).isEqualTo("INSTITUICAO_DEFINIDA_PELA_FAZENDA");
                    assertThat(f.campo()).isEqualTo("instituicaoId");
                });
        assertThat(Usina.nova(dados(1L, null), ComplementoUsina.VAZIO, 1, AGORA).getInstituicaoId())
                .isNull();
        assertThat(Usina.nova(dados(null, 2L), ComplementoUsina.VAZIO, 1, AGORA).getInstituicaoId())
                .isEqualTo(2L);
    }

    @Test
    void semFazendaNemInstituicaoERecusadaCom422() {
        assertThatThrownBy(() -> Usina.nova(dados(null, null), ComplementoUsina.VAZIO, 1, AGORA))
                .isInstanceOfSatisfying(FalhaUsinas.class, f -> {
                    assertThat(f.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
                    assertThat(f.codigo()).isEqualTo("INSTITUICAO_OBRIGATORIA");
                    assertThat(f.campo()).isEqualTo("instituicaoId");
                });
    }

    @Test
    void coordenadasVemJuntasDentroDosLimitesEArredondadasASeisCasas() {
        Usina usina = Usina.nova(
                dados(null, 2L),
                complemento(new BigDecimal("-20.46971249"), new BigDecimal("-54.62015"), null),
                1,
                AGORA);
        assertThat(usina.getLatitude()).isEqualByComparingTo("-20.469712");
        assertThat(usina.getLongitude()).isEqualByComparingTo("-54.620150");
        assertThat(usina.isRecebeNovosClientes()).isTrue();

        for (ComplementoUsina invalido : List.of(
                complemento(BigDecimal.ONE, null, null),
                complemento(null, BigDecimal.ONE, null),
                complemento(new BigDecimal("90.1"), BigDecimal.ZERO, null),
                complemento(BigDecimal.ZERO, new BigDecimal("-180.01"), null))) {
            assertThatThrownBy(() -> Usina.nova(dados(null, 2L), invalido, 1, AGORA))
                    .isInstanceOfSatisfying(
                            FalhaUsinas.class, f -> assertThat(f.campo()).isEqualTo("coordenadas"));
        }
    }

    @Test
    void potenciaPositivaComAteTresCasas() {
        assertThat(Usina.nova(dados(null, 2L), complemento(null, null, new BigDecimal("1200.500")), 1, AGORA)
                        .getPotenciaKwp())
                .isEqualByComparingTo("1200.5");
        for (String valor : List.of("0", "-1", "1.2345", "1000000000")) {
            assertThatThrownBy(
                            () -> Usina.nova(dados(null, 2L), complemento(null, null, new BigDecimal(valor)), 1, AGORA))
                    .isInstanceOfSatisfying(
                            FalhaUsinas.class, f -> assertThat(f.campo()).isEqualTo("potenciaKwp"));
        }
    }

    @Test
    void tagsLimpasSemRepeticaoEComLimite() {
        Map<String, String> tags = ComplementoUsinas.validarTags(Arrays.asList("Leste", " leste ", null, "  ", "Sólo"));
        assertThat(tags.values()).containsExactly("Leste", "Sólo");
        assertThat(ComplementoUsinas.paraHistorico(tags)).isEqualTo("Leste, Sólo");
        assertThat(ComplementoUsinas.paraHistorico(Map.of())).isNull();

        List<String> demais = java.util.stream.IntStream.rangeClosed(1, 21)
                .mapToObj(i -> "Tag " + i)
                .toList();
        assertThatThrownBy(() -> ComplementoUsinas.validarTags(demais))
                .isInstanceOfSatisfying(
                        FalhaUsinas.class, f -> assertThat(f.campo()).isEqualTo("tags"));
        assertThatThrownBy(() -> ComplementoUsinas.validarTags(List.of("x".repeat(41))))
                .isInstanceOf(FalhaUsinas.class);
    }

    @Test
    void estimativaPorMesSemRepetirEDeZeroEmDiante() {
        SortedMap<Integer, BigDecimal> meses = ComplementoUsinas.validarEstimativa(List.of(
                new EnergiaMes(2, new BigDecimal("1100.25")),
                new EnergiaMes(1, BigDecimal.ZERO),
                new EnergiaMes(3, null)));
        assertThat(meses.keySet()).containsExactly(1, 2);
        assertThat(ComplementoUsinas.paraHistorico(meses)).isEqualTo("Jan 0 kWh; Fev 1100.25 kWh");

        assertThat(campo(() -> ComplementoUsinas.validarEstimativa(List.of(new EnergiaMes(0, BigDecimal.ONE)))))
                .isEqualTo("estimativaMensal");
        assertThat(campo(() -> ComplementoUsinas.validarEstimativa(
                        List.of(new EnergiaMes(5, BigDecimal.ONE), new EnergiaMes(5, BigDecimal.TEN)))))
                .isEqualTo("estimativaMensal");
        assertThat(campo(() ->
                        ComplementoUsinas.validarEstimativa(List.of(new EnergiaMes(6, new BigDecimal("-0.001"))))))
                .isEqualTo("estimativaMensal.6");
        assertThat(campo(() ->
                        ComplementoUsinas.validarEstimativa(List.of(new EnergiaMes(7, new BigDecimal("1.0001"))))))
                .isEqualTo("estimativaMensal.7");
    }

    @Test
    void estimativasIguaisIgnoramEscala() {
        SortedMap<Integer, BigDecimal> a = new TreeMap<>(Map.of(1, new BigDecimal("10.000")));
        SortedMap<Integer, BigDecimal> b = new TreeMap<>(Map.of(1, new BigDecimal("10")));
        assertThat(ComplementoUsinas.iguais(a, b)).isTrue();
        assertThat(ComplementoUsinas.iguais(a, new TreeMap<>(Map.of(2, BigDecimal.TEN))))
                .isFalse();
    }

    private static String campo(Runnable acao) {
        try {
            acao.run();
        } catch (FalhaUsinas f) {
            return f.campo();
        }
        throw new AssertionError("Era esperada uma falha de validação.");
    }
}

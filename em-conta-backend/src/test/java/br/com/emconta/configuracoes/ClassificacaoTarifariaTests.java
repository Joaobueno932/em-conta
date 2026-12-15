package br.com.emconta.configuracoes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ClassificacaoTarifariaTests {

    @ParameterizedTest
    @CsvSource(
            nullValues = "-",
            value = {
                "B1, B1",
                "b1, B1",
                "B 1 Residencial, B1",
                "B3 - Comercial, B3",
                "B4, B4",
                "B2 Rural, B2",
                "MT, MT",
                "Média tensão, MT",
                "media tensao, MT",
                "B12, -",
                "A4, -",
                "Residencial, -",
                "'', -",
            })
    void leOCodigoComOuSemDescricao(String texto, String esperado) {
        assertThat(ClassificacaoTarifaria.ler(texto))
                .isEqualTo(Optional.ofNullable(esperado).map(ClassificacaoTarifaria::valueOf));
    }

    @ParameterizedTest
    @CsvSource({"B1, 0.9866", "B2, 0.9866", "B3, 0.9866", "MT, 0.9866", "B4, 0.7204"})
    void tarifaSemTributosDaCobrancaPelaClassificacao(String classificacao, double tarifa) {
        assertThat(ConfiguracaoSimulador.padrao()
                        .tarifaBaixaTensao(ClassificacaoTarifaria.valueOf(classificacao))
                        .semImposto())
                .isEqualTo(tarifa);
    }
}

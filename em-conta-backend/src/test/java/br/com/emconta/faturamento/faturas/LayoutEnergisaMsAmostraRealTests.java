package br.com.emconta.faturamento.faturas;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Conferência opcional com uma fatura real, que nunca entra no repositório: só roda com
 * {@code -Dfatura.real=<caminho do PDF>} (ex.: um arquivo copiado para {@code target/}, ignorado pelo Git).
 * Não compara nem imprime valores do documento, só que o layout foi reconhecido e que todos os campos
 * foram lidos sem pendência.
 */
@EnabledIfSystemProperty(named = "fatura.real", matches = ".+")
class LayoutEnergisaMsAmostraRealTests {

    @Test
    void faturaRealDoLayoutComprovadoELidaPorInteiro() throws Exception {
        LeituraPdf.Resultado leitura = LeituraPdf.ler(Path.of(System.getProperty("fatura.real")), 20);
        LayoutEnergisaMs.Extracao e = LayoutEnergisaMs.ler(leitura.segmentos()).orElseThrow();

        assertThat(e.pendencias()).isEmpty();
        assertThat(e.numeroUc()).matches(LayoutEnergisaMs.NUMERO_UC);
        DadosFatura d = e.dados();
        assertThat(d.competencia()).isNotNull();
        assertThat(d.valorConta()).isNotNull();
        assertThat(d.vencimento()).isNotNull();
        assertThat(d.leituraInicio()).isNotNull();
        assertThat(d.leituraFim()).isAfter(d.leituraInicio());
        assertThat(d.consumoKwh()).isNotNull();
        assertThat(d.energiaCompensadaKwh()).isNotNull();
    }
}

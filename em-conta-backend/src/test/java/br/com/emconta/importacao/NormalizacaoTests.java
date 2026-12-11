package br.com.emconta.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.associados.MarcaNegativacao;
import br.com.emconta.associados.ModeloComercial;
import br.com.emconta.associados.SituacaoAssociado;
import br.com.emconta.comercial.OportunidadesGdash;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Conversões com valores sintéticos no formato das planilhas do GDASH. */
class NormalizacaoTests {

    @Test
    void formatoDoNumeroDoClienteEUsinasDaCelula() {
        assertThat(Normalizacao.formatoUc("6/1234567-8")).isEqualTo(Normalizacao.FormatoUc.VALIDO);
        assertThat(Normalizacao.formatoUc("0012.345")).isEqualTo(Normalizacao.FormatoUc.VALIDO);
        assertThat(Normalizacao.formatoUc("RRX")).isEqualTo(Normalizacao.FormatoUc.INVALIDO);
        assertThat(Normalizacao.formatoUc("12A34")).isEqualTo(Normalizacao.FormatoUc.INVALIDO);
        assertThat(Normalizacao.formatoUc("111 * 222")).isEqualTo(Normalizacao.FormatoUc.VARIAS);
        assertThat(Normalizacao.formatoUc("111; 222")).isEqualTo(Normalizacao.FormatoUc.VARIAS);

        assertThat(Normalizacao.usinas("Usina A / Usina B e Usina C + usina a"))
                .containsExactly("Usina A", "Usina B", "Usina C");
        assertThat(Normalizacao.usinas("Usina Única")).containsExactly("Usina Única");
        assertThat(Normalizacao.usinas("  ")).isEmpty();
    }

    @Test
    void datasNumerosECompetencia() {
        assertThat(Normalizacao.data("2026-03-05")).contains(LocalDate.of(2026, 3, 5));
        assertThat(Normalizacao.data("5/3/2026")).contains(LocalDate.of(2026, 3, 5));
        assertThat(Normalizacao.data("05/03/2026 10:11")).contains(LocalDate.of(2026, 3, 5));
        assertThat(Normalizacao.data("ontem")).isEmpty();
        assertThat(Normalizacao.competencia("2026-02")).contains(YearMonth.of(2026, 2));
        assertThat(Normalizacao.competencia("02/2026")).contains(YearMonth.of(2026, 2));
        assertThat(Normalizacao.numero("1.234,56")).contains(new BigDecimal("1234.56"));
        assertThat(Normalizacao.numero("17.5")).contains(new BigDecimal("17.5"));
        assertThat(Normalizacao.instante("01/03/2026 10:00:00")).isPresent();
    }

    @Test
    void cepSoComOitoDigitosECidadeComUf() {
        assertThat(Normalizacao.cep("79000-000")).contains("79000000");
        assertThat(Normalizacao.cep("7900000")).isEmpty();
        assertThat(Normalizacao.cidade("Campo Grande, MS, Brasil"))
                .isEqualTo(new Normalizacao.Cidade("Campo Grande", "MS"));
        assertThat(Normalizacao.cidade("Dourados - MS")).isEqualTo(new Normalizacao.Cidade("Dourados", "MS"));
    }

    @Test
    void responsavelRmEListas() {
        assertThat(Normalizacao.responsavel("Fulana de Tal - Fulana@Exemplo.com"))
                .contains(new Normalizacao.Responsavel("Fulana de Tal", "fulana@exemplo.com"));
        assertThat(Normalizacao.responsavel("Em Conta")).isEmpty();
        assertThat(Normalizacao.responsavel("")).isEmpty();
        assertThat(Normalizacao.mesmoNome("Fulana de Tal", "FULANA DE TAL SOBRENOME"))
                .isTrue();
        assertThat(Normalizacao.mesmoNome("Fulana", "Beltrana")).isFalse();
        assertThat(Normalizacao.estadoCivil("Viuvo(a) - Viúvo(a)")).isEqualTo("VIUVO");
        assertThat(Normalizacao.nacionalidade("BRASILEIRO")).isEqualTo("BRASILEIRA");
        assertThat(Normalizacao.nacionalidade("CNPJ")).isNull();
        assertThat(Normalizacao.origem("PROSPECÇÃO PASSIVA")).isEqualTo("PROSPECCAO_COMERCIAL");
        assertThat(Normalizacao.origem("INDICAÇÃO FIEMS")).isEqualTo("INDICACAO");
        assertThat(Normalizacao.origem("PREF EXEMPLO")).isEqualTo("OUTRO");
        List<String> desconhecidas = new ArrayList<>();
        assertThat(Normalizacao.negativacao("SCPC - PROTESTO - COBRANÇA JUDICIAL", desconhecidas))
                .containsExactlyInAnyOrder(
                        MarcaNegativacao.SCPC, MarcaNegativacao.PROTESTO, MarcaNegativacao.COBRANCA_JUDICIAL);
        assertThat(desconhecidas).isEmpty();
        assertThat(Normalizacao.chaveUc("0012.345-6/7")).isEqualTo("1234567");
        assertThat(Normalizacao.telefone("+55 (67) 99999-0000")).isEqualTo("67999990000");
    }

    @Test
    void tabelaDeStatus() {
        assertThat(StatusGdash.de("COMPENSAÇÃO DE CRÉDITOS").orElseThrow())
                .returns(SituacaoAssociado.ATIVO, StatusGdash::situacao)
                .returns(StatusGdash.TAG_COMPENSACAO, StatusGdash::tag);
        assertThat(StatusGdash.de("DESCADASTRAR").orElseThrow().descadastrar()).isTrue();
        assertThat(StatusGdash.de("CADASTRAR NO RATEIO").orElseThrow().situacao())
                .isEqualTo(SituacaoAssociado.CADASTRADO);
        assertThat(StatusGdash.de("UC INATIVA").orElseThrow().situacao()).isEqualTo(SituacaoAssociado.INATIVO);
        assertThat(StatusGdash.de("LOCAÇÃO").orElseThrow().modelo()).isEqualTo(ModeloComercial.LOCACAO);
        assertThat(StatusGdash.de("BENEMÉRITO").orElseThrow().situacao()).isEqualTo(SituacaoAssociado.BENEMERITO);
        assertThat(StatusGdash.de("LP NOVO").orElseThrow().etapa()).isEqualTo(OportunidadesGdash.Etapa.OPORTUNIDADE);
        assertThat(StatusGdash.de("EM NEGOCIAÇÃO").orElseThrow().etapa())
                .isEqualTo(OportunidadesGdash.Etapa.NEGOCIACAO);
        assertThat(StatusGdash.de("GERADORA").orElseThrow().destino()).isEqualTo(StatusGdash.Destino.IGNORADO);
        assertThat(StatusGdash.de("")).isEmpty();
        assertThat(StatusGdash.de("QUALQUER")).isEmpty();
        assertThat(ModeloComercialLote.modelo("Locação")).contains(ModeloComercial.LOCACAO);
    }
}

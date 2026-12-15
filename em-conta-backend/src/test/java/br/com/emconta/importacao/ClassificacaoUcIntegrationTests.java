package br.com.emconta.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.associados.ClassificacoesUc;
import br.com.emconta.associados.ClassificacoesUc.ResultadoFatura;
import br.com.emconta.configuracoes.ClassificacaoTarifaria;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * Classificação tarifária da UC: tela da UC (com histórico), lote por planilha (simulação e gravação) e fatura lida (só
 * preenche a vazia; divergência abre pendência e não altera a UC).
 */
class ClassificacaoUcIntegrationTests extends ApiIntegracao {

    @Autowired
    ClassificacaoUcLote lote;

    @Autowired
    ClassificacoesUc classificacoes;

    @TempDir
    Path pasta;

    @Test
    void editaNaTelaDaUcComHistoricoERecusaValorDesconhecido() throws Exception {
        Navegador admin = administrador();
        long[] au = associadoComUc(admin);
        String url = "/api/v1/associados/" + au[0] + "/ucs/" + au[1];
        JsonNode uc = corpo(admin.get(url));
        assertThat(uc.get("classificacaoTarifaria").asString()).isEqualTo("B1");

        MockHttpServletResponse editada =
                admin.put(url, Map.of("versao", uc.get("versao").asLong(), "classificacaoTarifaria", "B3"));
        assertThat(editada.getStatus()).isEqualTo(200);
        assertThat(corpo(editada).get("classificacaoTarifaria").asString()).isEqualTo("B3");
        assertThat(admin.get("/api/v1/associados/" + au[0] + "/historico").getContentAsString(StandardCharsets.UTF_8))
                .contains("classificacaoTarifaria")
                .contains("B3 — Demais classes");

        assertThat(admin.put(
                                url,
                                Map.of("versao", corpo(editada).get("versao").asLong(), "classificacaoTarifaria", "B9"))
                        .getStatus())
                .isEqualTo(400);
    }

    @Test
    void faturaLidaSoPreencheAVaziaEDivergenciaAbrePendencia() {
        Navegador admin = administrador();
        long[] au = associadoComUc(admin);
        long autor = autor();
        semClassificacao(au[1]);

        assertThat(classificacoes.conferirPelaFatura(autor, au[1], ClassificacaoTarifaria.B3, "2026-11"))
                .isEqualTo(ResultadoFatura.PREENCHIDA);
        assertThat(classificacao(au[1])).isEqualTo("B3");
        assertThat(classificacoes.conferirPelaFatura(autor, au[1], ClassificacaoTarifaria.B3, "2026-12"))
                .isEqualTo(ResultadoFatura.IGUAL);

        // Diferente: a UC não muda e abre uma pendência (uma só, mesmo lendo de novo).
        assertThat(classificacoes.conferirPelaFatura(autor, au[1], ClassificacaoTarifaria.B1, "2026-12"))
                .isEqualTo(ResultadoFatura.DIVERGENTE);
        classificacoes.conferirPelaFatura(autor, au[1], ClassificacaoTarifaria.B1, "2027-01");
        assertThat(classificacao(au[1])).isEqualTo("B3");
        assertThat(jdbc.sql("select count(*) from pendencia where associado_id = :a and regra ="
                                + " 'CLASSIFICACAO_DIVERGENTE' and situacao = 'ABERTA' and categoria = 'UC'")
                        .param("a", au[0])
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
    }

    @Test
    void loteSimulaSemGravarEGravaComHistorico() throws Exception {
        Navegador admin = administrador();
        long[] au = associadoComUc(admin);
        semClassificacao(au[1]);
        String numero = corpo(admin.get("/api/v1/associados/" + au[0] + "/ucs/" + au[1]))
                .get("numero")
                .asString();
        Path arquivo = pasta.resolve("classificacoes.csv");
        Files.writeString(
                arquivo,
                "Número da UC;Classificação\n" + numero + ";B4 Iluminação\n" + numero + ";B1\n" + "0999999999999;B1\n"
                        + numeroUc() + ";Comercial\n",
                StandardCharsets.UTF_8);
        long autor = autor();

        ImportadorGdash.Execucao simulada = lote.executar(new ClassificacaoUcLote.Opcoes(arquivo, pasta, autor, false));
        assertThat(simulada.contagens())
                .containsEntry("classificacoes.atualizado", 1L)
                .containsEntry("classificacoes.recusadas", 3L);
        assertThat(classificacao(au[1])).isNull();
        assertThat(Files.readString(simulada.resumo(), StandardCharsets.UTF_8)).contains("SIMULAÇÃO");

        lote.executar(new ClassificacaoUcLote.Opcoes(arquivo, pasta, autor, true));
        assertThat(classificacao(au[1])).isEqualTo("B4");
        assertThat(admin.get("/api/v1/associados/" + au[0] + "/historico").getContentAsString(StandardCharsets.UTF_8))
                .contains("B4 — Iluminação pública");
        ImportadorGdash.Execucao denovo = lote.executar(new ClassificacaoUcLote.Opcoes(arquivo, pasta, autor, true));
        assertThat(denovo.contagens()).containsEntry("classificacoes.sem_mudanca", 1L);
    }

    private void semClassificacao(long ucId) {
        jdbc.sql("update unidade_consumidora set classificacao_tarifaria = null where id = :id")
                .param("id", ucId)
                .update();
    }

    private String classificacao(long ucId) {
        return jdbc.sql("select classificacao_tarifaria from unidade_consumidora where id = :id")
                .param("id", ucId)
                .query((rs, n) -> rs.getString(1))
                .list()
                .getFirst();
    }

    private long autor() {
        return jdbc.sql("select min(id) from usuario").query(Long.class).single();
    }
}

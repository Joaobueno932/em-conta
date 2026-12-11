package br.com.emconta.configuracoes;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Tabela de feriados (Configurações) e calendário de dias úteis, sobre MySQL real. */
class FeriadosIntegrationTests extends ApiIntegracao {

    @Autowired
    CalendarioDiasUteis calendario;

    @Test
    void cargaInicialDe2027TemOsFeriadosNacionaisDeMsEDeCampoGrande() {
        List<String> datas = new ArrayList<>();
        corpo(administrador().get("/api/v1/feriados?ano=2027"))
                .forEach(f -> datas.add(
                        f.get("data").asString() + " " + f.get("abrangencia").asString()));
        assertThat(datas)
                .containsExactly(
                        "2027-01-01 NACIONAL",
                        "2027-03-26 NACIONAL",
                        "2027-04-21 NACIONAL",
                        "2027-05-01 NACIONAL",
                        "2027-08-26 CAMPO_GRANDE",
                        "2027-09-07 NACIONAL",
                        "2027-10-11 MS",
                        "2027-10-12 NACIONAL",
                        "2027-11-02 NACIONAL",
                        "2027-11-15 NACIONAL",
                        "2027-11-20 NACIONAL",
                        "2027-12-25 NACIONAL");
    }

    @Test
    void diasUteisPulamFimDeSemanaEFeriados() {
        // Sexta-feira Santa (26/03/2027) e o fim de semana: o dia útil seguinte à quinta é a segunda.
        assertThat(calendario.somarDiasUteis(LocalDate.of(2027, 3, 25), 1)).isEqualTo(LocalDate.of(2027, 3, 29));
        assertThat(calendario.diasUteisEntre(LocalDate.of(2027, 3, 25), LocalDate.of(2027, 3, 29)))
                .isEqualTo(1);
        // Sábado com zero dias: o próximo dia útil.
        assertThat(calendario.somarDiasUteis(LocalDate.of(2027, 3, 27), 0)).isEqualTo(LocalDate.of(2027, 3, 29));
        // Aniversário de Campo Grande (quinta) não é útil; a sexta seguinte é.
        assertThat(calendario.diaUtil(LocalDate.of(2027, 8, 26))).isFalse();
        assertThat(calendario.diaUtil(LocalDate.of(2027, 8, 27))).isTrue();
        // 5 dias úteis a partir de sexta, 08/10/2027: 11/10 (MS) e 12/10 (nacional) não contam.
        assertThat(calendario.somarDiasUteis(LocalDate.of(2027, 10, 8), 5)).isEqualTo(LocalDate.of(2027, 10, 19));
        assertThat(calendario.diasUteisEntre(LocalDate.of(2027, 10, 8), LocalDate.of(2027, 10, 8)))
                .isZero();
    }

    @Test
    void incluirAlterarEExcluirExigemJustificativaEVersaoEVaoParaAAuditoria() {
        Navegador admin = administrador();
        LocalDate dia = LocalDate.of(2099, 6, 10); // quarta-feira
        assertThat(calendario.diaUtil(dia)).isTrue();

        MockHttpServletResponse curta = admin.post(
                "/api/v1/feriados",
                Map.of(
                        "data",
                        dia.toString(),
                        "nome",
                        "Teste",
                        "abrangencia",
                        "CAMPO_GRANDE",
                        "justificativa",
                        "curta"));
        assertThat(curta.getStatus()).isEqualTo(400);
        assertThat(corpo(curta).get("campos").has("justificativa")).isTrue();

        MockHttpServletResponse criado = admin.post(
                "/api/v1/feriados",
                Map.of(
                        "data", dia.toString(),
                        "nome", "Feriado sintético",
                        "abrangencia", "CAMPO_GRANDE",
                        "justificativa", "Decreto municipal de teste"));
        assertThat(criado.getStatus()).isEqualTo(201);
        JsonNode feriado = corpo(criado);
        long id = feriado.get("id").asLong();
        assertThat(feriado.get("abrangenciaRotulo").asString()).isEqualTo("Municipal (Campo Grande)");
        assertThat(calendario.diaUtil(dia)).isFalse();

        MockHttpServletResponse repetido = admin.post(
                "/api/v1/feriados",
                Map.of(
                        "data", dia.toString(),
                        "nome", "Outro",
                        "abrangencia", "NACIONAL",
                        "justificativa", "Repetido na mesma data"));
        assertThat(repetido.getStatus()).isEqualTo(409);
        assertThat(codigo(repetido)).isEqualTo("FERIADO_JA_CADASTRADO");

        LocalDate outroDia = dia.plusDays(1);
        MockHttpServletResponse alterado = admin.put(
                "/api/v1/feriados/" + id,
                Map.of(
                        "versao", feriado.get("versao").asLong(),
                        "data", outroDia.toString(),
                        "nome", "Feriado sintético",
                        "abrangencia", "MS",
                        "justificativa", "Data corrigida pelo decreto"));
        assertThat(alterado.getStatus()).isEqualTo(200);
        assertThat(calendario.diaUtil(dia)).isTrue();
        assertThat(calendario.diaUtil(outroDia)).isFalse();
        MockHttpServletResponse antiga = admin.put(
                "/api/v1/feriados/" + id,
                Map.of(
                        "versao", feriado.get("versao").asLong(),
                        "data", outroDia.toString(),
                        "nome", "Outro nome",
                        "abrangencia", "MS",
                        "justificativa", "Versão antiga aqui"));
        assertThat(codigo(antiga)).isEqualTo("CONFLITO_CONCORRENTE");

        MockHttpServletResponse excluido = admin.post(
                "/api/v1/feriados/" + id + "/exclusao",
                Map.of("versao", corpo(alterado).get("versao").asLong(), "justificativa", "Decreto revogado no teste"));
        assertThat(excluido.getStatus()).isEqualTo(204);
        assertThat(calendario.diaUtil(outroDia)).isTrue();
        assertThat(corpo(admin.get("/api/v1/feriados?ano=2099"))).isEmpty();

        List<String> acoes = new ArrayList<>();
        corpo(admin.get("/api/v1/auditoria?area=FERIADOS&tamanho=3"))
                .get("itens")
                .forEach(r -> acoes.add(r.get("acao").asString()));
        assertThat(acoes).containsExactly("EXCLUSAO", "ALTERACAO", "INCLUSAO");
    }

    @Test
    void soQuemEditaConfiguracoesMexeNosFeriados() {
        Navegador leitor = comPermissoes(Permissao.CONFIGURACOES_CONSULTAR);
        assertThat(leitor.get("/api/v1/feriados?ano=2027").getStatus()).isEqualTo(200);
        assertThat(leitor.post(
                                "/api/v1/feriados",
                                Map.of(
                                        "data", "2099-07-01",
                                        "nome", "Sem permissão",
                                        "abrangencia", "NACIONAL",
                                        "justificativa", "Tentativa sem permissão"))
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR)
                        .get("/api/v1/feriados?ano=2027")
                        .getStatus())
                .isEqualTo(403);
    }
}

package br.com.emconta.atendimento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * Indicadores do Dashboard calculados das tabelas atd_*, sobre MySQL real. Os instantes são reescritos depois do
 * fluxo pela API, num dia sem outros atendimentos, para os tempos serem exatos.
 */
class IndicadoresIntegrationTests extends AtendimentoIntegracao {

    /** 10/03/2031, 09:00 em Campo Grande (UTC-4): dia reservado a este teste. */
    private static final Instant T0 = Instant.parse("2031-03-10T13:00:00Z");

    @Test
    void periodoCalculaEsperaPrimeiraRespostaDuracaoEDesempenho() throws Exception {
        Navegador admin = administrador();
        long setor = novoSetor(admin);

        // Atendimento 1: entra 09:00, assumido 09:03, 1ª resposta 09:05, encerrado 09:20.
        long a1 = assumido(admin, numeroUnico());
        responder(admin, a1, "Olá, já vejo");
        encerrar(admin, a1);
        reescrever(a1, setor, T0, T0.plusSeconds(180), T0.plusSeconds(300), T0.plusSeconds(1200));
        // O cliente volta a escrever às 09:04 (depois da atribuição); a resposta das 09:05 conta 60 s na média.
        jdbc.sql("update atd_mensagem set criado_em = :quando where atendimento_id = :id and direcao = 'ENTRADA'")
                .param("quando", Timestamp.from(T0.plusSeconds(240)))
                .param("id", a1)
                .update();

        // Atendimento 2: entra 10:00, assumido 10:01, encerrado 10:11 sem resposta do atendente.
        long a2 = assumido(admin, numeroUnico());
        encerrar(admin, a2);
        Instant t2 = T0.plusSeconds(3600);
        reescrever(a2, setor, t2, t2.plusSeconds(60), null, t2.plusSeconds(660));

        JsonNode p = corpo(
                admin.get("/api/v1/atendimento/indicadores/periodo?de=2031-03-10&ate=2031-03-10&setorId=" + setor));
        assertThat(p.get("finalizados").asLong()).isEqualTo(2);
        JsonNode tempos = p.get("tempos");
        assertThat(tempos.get("esperaMedia").asLong()).isEqualTo(120); // (180 + 60) / 2
        assertThat(tempos.get("primeiraRespostaMedia").asLong()).isEqualTo(120); // só o 1º respondeu
        assertThat(tempos.get("duracaoMedia").asLong()).isEqualTo(810); // (1020 + 600) / 2
        assertThat(tempos.get("respostaMedia").asLong()).isEqualTo(60); // 09:04 → 09:05; o 2º não teve resposta
        assertThat(p.get("finalizadosPorHoraDeAbertura").get(9).asLong()).isEqualTo(1);
        assertThat(p.get("finalizadosPorHoraDeAbertura").get(10).asLong()).isEqualTo(1);
        assertThat(p.get("porSetor").get(0).get("quantidade").asLong()).isEqualTo(2);
        JsonNode desempenho = p.get("desempenho").get(0);
        assertThat(desempenho.get("finalizados").asLong()).isEqualTo(2);
        assertThat(desempenho.get("nome").asString()).startsWith("Pessoa ");
        assertThat(p.get("fuso").asString()).isEqualTo("America/Campo_Grande");

        // Fora do período, nada.
        assertThat(corpo(admin.get("/api/v1/atendimento/indicadores/periodo?de=2031-03-11&ate=2031-03-12&setorId="
                                + setor))
                        .get("finalizados")
                        .asLong())
                .isZero();
        assertThat(admin.get("/api/v1/atendimento/indicadores/periodo?de=2031-03-12&ate=2031-03-11")
                        .getStatus())
                .isEqualTo(400);
        assertThat(admin.get("/api/v1/atendimento/indicadores/periodo?de=ontem&ate=2031-03-11")
                        .getStatus())
                .isEqualTo(400);
    }

    @Test
    void aoVivoMostraAFilaComAEsperaAtualEAEquipe() throws Exception {
        Navegador admin = administrador();
        long setor = novoSetor(admin);
        long naFila = novoAtendimento(numeroUnico());
        Instant entrada = Instant.now().minus(10, ChronoUnit.MINUTES);
        jdbc.sql("update atd_atendimento set setor_id = :setor, iniciado_em = :entrada where id = :id")
                .param("setor", setor)
                .param("entrada", Timestamp.from(entrada))
                .param("id", naFila)
                .update();
        long emAndamento = assumido(admin, numeroUnico());
        jdbc.sql("update atd_atendimento set setor_id = :setor where id = :id")
                .param("setor", setor)
                .param("id", emAndamento)
                .update();

        JsonNode v = corpo(admin.get("/api/v1/atendimento/indicadores/ao-vivo?setorId=" + setor));
        assertThat(v.get("emEspera").asLong()).isEqualTo(1);
        assertThat(v.get("emAndamento").asLong()).isEqualTo(1);
        assertThat(v.get("esperaMaxima").asLong()).isBetween(590L, 900L);
        JsonNode primeiro = v.get("maiorEspera").get(0);
        assertThat(primeiro.get("atendimentoId").asLong()).isEqualTo(naFila);
        assertThat(v.get("esperaPorSetor").get(0).get("id").asLong()).isEqualTo(setor);
        assertThat(v.get("abertosHojePorHora")).hasSize(24);
        boolean naEquipe = false;
        for (JsonNode a : v.get("equipe")) {
            if (a.get("emAndamento").asLong() >= 1 && a.get("nome").asString().startsWith("Pessoa ")) {
                naEquipe = true;
            }
        }
        assertThat(naEquipe).isTrue();
    }

    @Test
    void indicadoresExigemPermissaoPropria() {
        assertThat(new Navegador(mvc, json)
                        .get("/api/v1/atendimento/indicadores/ao-vivo")
                        .getStatus())
                .isEqualTo(401);
        assertThat(comPermissoes(Permissao.ATENDIMENTO_CONSULTAR)
                        .get("/api/v1/atendimento/indicadores/ao-vivo")
                        .getStatus())
                .isEqualTo(403);
        Navegador gestor = comPermissoes(Permissao.ATENDIMENTO_CONSULTAR_INDICADORES);
        assertThat(gestor.get("/api/v1/atendimento/indicadores/ao-vivo").getStatus())
                .isEqualTo(200);
        assertThat(gestor.get("/api/v1/atendimento/indicadores/periodo?de=2031-01-01&ate=2031-01-31")
                        .getStatus())
                .isEqualTo(200);
    }

    // ------------------------------------------------------------------ apoio

    private long novoSetor(Navegador admin) {
        return corpo(admin.post(
                        "/api/v1/atendimento/setores",
                        Map.of("nome", "Setor " + UUID.randomUUID().toString().substring(0, 8))))
                .get("id")
                .asLong();
    }

    private void encerrar(Navegador admin, long atendimento) {
        assertThat(admin.post(url(atendimento, "encerramento"), Map.of("versao", versao(atendimento)))
                        .getStatus())
                .isEqualTo(204);
    }

    /** Põe os instantes do atendimento no dia reservado (entrada, atribuição, 1ª resposta e encerramento). */
    private void reescrever(
            long atendimento, long setor, Instant entrada, Instant atribuicao, Instant resposta, Instant encerrado) {
        jdbc.sql("update atd_atendimento set setor_id = :setor, iniciado_em = :entrada, assumido_em = :atribuicao,"
                        + " encerrado_em = :encerrado where id = :id")
                .param("setor", setor)
                .param("entrada", Timestamp.from(entrada))
                .param("atribuicao", Timestamp.from(atribuicao))
                .param("encerrado", Timestamp.from(encerrado))
                .param("id", atendimento)
                .update();
        jdbc.sql("update atd_evento set ocorrido_em = :quando where atendimento_id = :id and tipo = 'ASSUMIDO'")
                .param("quando", Timestamp.from(atribuicao))
                .param("id", atendimento)
                .update();
        jdbc.sql("update atd_mensagem set criado_em = :quando where atendimento_id = :id and direcao = 'ENTRADA'")
                .param("quando", Timestamp.from(entrada))
                .param("id", atendimento)
                .update();
        if (resposta != null) {
            jdbc.sql("update atd_mensagem set criado_em = :quando where atendimento_id = :id and direcao = 'SAIDA'"
                            + " and origem = 'ATENDENTE'")
                    .param("quando", Timestamp.from(resposta))
                    .param("id", atendimento)
                    .update();
        }
    }
}

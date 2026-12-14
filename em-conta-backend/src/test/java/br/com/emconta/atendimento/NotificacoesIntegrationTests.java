package br.com.emconta.atendimento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Perfil;
import br.com.emconta.acesso.usuarios.Usuario;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * Estrutura de notificações: o evento de transferência de atendimento vira notificação do destinatário depois do
 * commit (ouvinte do Spring Modulith com registro JDBC), com lista, contador e leitura, sobre MySQL real.
 */
class NotificacoesIntegrationTests extends AtendimentoIntegracao {

    @Test
    void transferenciaNotificaODestinatarioELeituraSoMarcaAPropria() throws Exception {
        Navegador origem = administrador();
        String emailDestino = emailUnico("destino");
        Usuario destino = criarAtivo(emailDestino, Perfil.ADMINISTRADOR);
        Navegador recebe = logado(emailDestino);
        long atendimento = assumido(origem, numeroUnico());

        assertThat(origem.post(
                                url(atendimento, "transferencia"),
                                Map.of("versao", versao(atendimento), "destinoId", destino.getId()))
                        .getStatus())
                .isEqualTo(204);

        JsonNode pagina = aguardarNotificacao(recebe);
        JsonNode n = pagina.get("itens").get(0);
        assertThat(n.get("tipo").asString()).isEqualTo("ATENDIMENTO_TRANSFERIDO");
        assertThat(n.get("titulo").asString()).isEqualTo("Atendimento transferido para você");
        assertThat(n.get("detalhe").asString()).contains("transferido por Pessoa ");
        assertThat(n.get("referenciaTipo").asString()).isEqualTo("ATENDIMENTO");
        assertThat(n.get("referenciaId").asLong()).isEqualTo(atendimento);
        assertThat(n.get("lidaEm").isNull()).isTrue();
        assertThat(pagina.get("naoLidas").asLong()).isEqualTo(1);
        // Quem transferiu não recebe nada; o registro do Modulith fica concluído.
        assertThat(corpo(origem.get("/api/v1/notificacoes")).get("totalItens").asLong())
                .isZero();
        assertThat(jdbc.sql("select count(*) from EVENT_PUBLICATION where EVENT_TYPE like '%AtendimentoTransferido'"
                                + " and COMPLETION_DATE is null")
                        .query(Long.class)
                        .single())
                .isZero();

        long id = n.get("id").asLong();
        assertThat(origem.post("/api/v1/notificacoes/" + id + "/leitura", null).getStatus())
                .isEqualTo(404);
        assertThat(recebe.post("/api/v1/notificacoes/" + id + "/leitura", null).getStatus())
                .isEqualTo(204);
        JsonNode lida = corpo(recebe.get("/api/v1/notificacoes")).get("itens").get(0);
        String primeiraLeitura = lida.get("lidaEm").asString();
        assertThat(recebe.post("/api/v1/notificacoes/" + id + "/leitura", null).getStatus())
                .isEqualTo(204);
        assertThat(corpo(recebe.get("/api/v1/notificacoes"))
                        .get("itens")
                        .get(0)
                        .get("lidaEm")
                        .asString())
                .isEqualTo(primeiraLeitura);
        assertThat(corpo(recebe.get("/api/v1/notificacoes?naoLidas=true"))
                        .get("totalItens")
                        .asLong())
                .isZero();
    }

    @Test
    void lerTodasZeraOContadorEExigeSessao() throws Exception {
        String email = emailUnico("muitas");
        Usuario usuario = criarAtivo(email, Perfil.ADMINISTRADOR);
        Navegador eu = logado(email);
        for (int i = 0; i < 3; i++) {
            jdbc.sql(
                            "insert into notificacao (usuario_id, tipo, titulo, criada_em) values (:u, 'TESTE', 'Aviso', now(6))")
                    .param("u", usuario.getId())
                    .update();
        }
        assertThat(corpo(eu.get("/api/v1/notificacoes?tamanho=2"))
                        .get("naoLidas")
                        .asLong())
                .isEqualTo(3);
        assertThat(eu.post("/api/v1/notificacoes/leitura", null).getStatus()).isEqualTo(204);
        assertThat(corpo(eu.get("/api/v1/notificacoes")).get("naoLidas").asLong())
                .isZero();
        assertThat(new Navegador(mvc, json).get("/api/v1/notificacoes").getStatus())
                .isEqualTo(401);
    }

    /** O ouvinte roda depois do commit, em outra thread: espera até 10 s. */
    @Test
    void mencaoEmNotaNotificaQuemFoiMencionadoMenosOAutor() throws Exception {
        Navegador autor = administrador();
        String email = emailUnico("mencionada");
        Usuario mencionada = criarAtivo(email, Perfil.ADMINISTRADOR);
        Navegador ela = logado(email);
        long associado = corpo(autor.post(
                        "/api/v1/associados",
                        Map.of("tipo", "PJ", "documento", cnpjValido(), "nome", "Empresa " + UUID.randomUUID())))
                .get("id")
                .asLong();

        assertThat(autor.post(
                                "/api/v1/associados/" + associado + "/notas",
                                Map.of("texto", "Confira o contrato", "mencoes", List.of(mencionada.getId())))
                        .getStatus())
                .isEqualTo(201);

        JsonNode n = aguardarNotificacao(ela).get("itens").get(0);
        assertThat(n.get("tipo").asString()).isEqualTo("MENCAO_EM_NOTA");
        assertThat(n.get("titulo").asString()).endsWith("mencionou você numa nota");
        assertThat(n.get("referenciaTipo").asString()).isEqualTo("ASSOCIADO");
        assertThat(n.get("referenciaId").asLong()).isEqualTo(associado);
        assertThat(n.toString()).doesNotContain("Confira o contrato");
    }

    @Test
    void preferenciasDesligamOTipoMenosOsObrigatorios() throws Exception {
        String email = emailUnico("prefere");
        Usuario destino = criarAtivo(email, Perfil.ADMINISTRADOR);
        Navegador eu = logado(email);

        JsonNode preferencias = corpo(eu.get("/api/v1/notificacoes/preferencias"));
        // 7 tipos + 4 avisos de inadimplência (14/12/2026).
        assertThat(preferencias).hasSize(11);
        preferencias.forEach(p -> assertThat(p.get("ativa").asBoolean()).isTrue());

        assertThat(codigo(eu.put("/api/v1/notificacoes/preferencias/MENCAO_EM_NOTA", Map.of("ativa", false))))
                .isEqualTo("NOTIFICACAO_OBRIGATORIA");
        assertThat(codigo(eu.put("/api/v1/notificacoes/preferencias/PENDENCIA_ATRIBUIDA", Map.of("ativa", false))))
                .isEqualTo("NOTIFICACAO_OBRIGATORIA");
        JsonNode depois =
                corpo(eu.put("/api/v1/notificacoes/preferencias/ATENDIMENTO_TRANSFERIDO", Map.of("ativa", false)));
        depois.forEach(p -> assertThat(p.get("ativa").asBoolean())
                .isEqualTo(!p.get("tipo").asString().equals("ATENDIMENTO_TRANSFERIDO")));

        // Transferência para quem desligou o tipo: a transferência acontece, a notificação não.
        Navegador origem = administrador();
        long atendimento = assumido(origem, numeroUnico());
        assertThat(origem.post(
                                url(atendimento, "transferencia"),
                                Map.of("versao", versao(atendimento), "destinoId", destino.getId()))
                        .getStatus())
                .isEqualTo(204);
        Thread.sleep(1500);
        assertThat(corpo(eu.get("/api/v1/notificacoes")).get("totalItens").asLong())
                .isZero();
        assertThat(new Navegador(mvc, json)
                        .get("/api/v1/notificacoes/preferencias")
                        .getStatus())
                .isEqualTo(401);
    }

    private JsonNode aguardarNotificacao(Navegador navegador) throws InterruptedException {
        Instant limite = Instant.now().plus(Duration.ofSeconds(10));
        while (Instant.now().isBefore(limite)) {
            JsonNode pagina = corpo(navegador.get("/api/v1/notificacoes"));
            if (pagina.get("totalItens").asLong() > 0) {
                return pagina;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("A notificação não chegou em 10 s.");
    }
}

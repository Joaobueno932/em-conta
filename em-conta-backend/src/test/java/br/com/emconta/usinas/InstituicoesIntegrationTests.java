package br.com.emconta.usinas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.emconta.ApiIntegracao;
import br.com.emconta.acesso.Navegador;
import br.com.emconta.acesso.usuarios.Permissao;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * Instituição (investidor) da fazenda, herdada pelas usinas; a usina sem fazenda tem a própria. Regra
 * confirmada em 04/12/2026, sobre MySQL real.
 */
class InstituicoesIntegrationTests extends ApiIntegracao {

    private static final LocalDate HOJE = LocalDate.now(ZoneId.of("America/Campo_Grande"));

    @Test
    void cadastraComCodigoRenomeiaENaoRepeteNome() {
        Navegador admin = administrador();
        String marca = marca();

        MockHttpServletResponse criada = admin.post("/api/v1/instituicoes", Map.of("nome", "  Fundo   Solar " + marca));
        assertThat(criada.getStatus()).isEqualTo(201);
        JsonNode i = corpo(criada);
        assertThat(i.get("nome").asString()).isEqualTo("Fundo Solar " + marca);
        assertThat(i.get("codigo").asString())
                .isEqualTo("INS-%04d".formatted(i.get("id").asLong()));
        assertThat(i.get("ativa").asBoolean()).isTrue();

        // O mesmo nome, sem diferenciar acentos e caixa, é recusado.
        MockHttpServletResponse repetida = admin.post("/api/v1/instituicoes", Map.of("nome", "FUNDO SÓLAR " + marca));
        assertThat(repetida.getStatus()).isEqualTo(409);
        assertThat(codigo(repetida)).isEqualTo("INSTITUICAO_JA_CADASTRADA");
        assertThat(corpo(admin.post("/api/v1/instituicoes", Map.of("nome", " ")))
                        .get("campos")
                        .has("nome"))
                .isTrue();

        long id = i.get("id").asLong();
        MockHttpServletResponse renomeada =
                admin.put("/api/v1/instituicoes/" + id, Map.of("versao", 0, "nome", "Fundo Leste " + marca));
        assertThat(renomeada.getStatus()).isEqualTo(200);
        assertThat(codigo(admin.put("/api/v1/instituicoes/" + id, Map.of("versao", 0, "nome", "Outro " + marca))))
                .isEqualTo("CONFLITO_CONCORRENTE");

        JsonNode lista = corpo(admin.get("/api/v1/instituicoes?busca=" + marca));
        assertThat(lista.get("totalItens").asLong()).isEqualTo(1);
        assertThat(lista.get("itens").get(0).get("nome").asString()).isEqualTo("Fundo Leste " + marca);
        assertThat(corpo(admin.get("/api/v1/instituicoes?busca=INS-" + id))
                        .get("totalItens")
                        .asLong())
                .isEqualTo(1);

        List<String> acoes = acoes(corpo(admin.get("/api/v1/instituicoes/" + id + "/historico")));
        assertThat(acoes).containsExactly("INSTITUICAO_ALTERADA", "INSTITUICAO_CADASTRADA");
    }

    @Test
    void usinaHerdaAInstituicaoDaFazendaESemFazendaTemAPropria() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);
        long b = novaInstituicao(admin);
        long fazendaA = novaFazenda(admin, a);
        long fazendaSem = novaFazenda(admin, null);
        long naFazenda = novaUsina(admin, Map.of("fazendaId", fazendaA));
        long direta = novaUsina(admin, Map.of("instituicaoId", b));
        // Usina antiga, de antes da regra: sem fazenda nem instituição, continua legível e listada.
        long semNada = usinaAntigaSemInstituicao();

        JsonNode herdada = corpo(admin.get("/api/v1/usinas/" + naFazenda));
        assertThat(herdada.get("instituicao").get("id").asLong()).isEqualTo(a);
        assertThat(herdada.get("instituicaoPelaFazenda").asBoolean()).isTrue();
        JsonNode propria = corpo(admin.get("/api/v1/usinas/" + direta));
        assertThat(propria.get("instituicao").get("id").asLong()).isEqualTo(b);
        assertThat(propria.get("instituicaoPelaFazenda").asBoolean()).isFalse();
        assertThat(corpo(admin.get("/api/v1/usinas/" + semNada))
                        .get("instituicao")
                        .isNull())
                .isTrue();
        assertThat(ids(corpo(admin.get("/api/v1/usinas?busca=USN-" + semNada)))).containsExactly(semNada);

        // A visão é a única fonte: filtro e listagem usam a instituição efetiva.
        assertThat(ids(corpo(admin.get("/api/v1/usinas?instituicaoId=" + a)))).containsExactly(naFazenda);
        assertThat(ids(corpo(admin.get("/api/v1/usinas?instituicaoId=" + b)))).containsExactly(direta);
        JsonNode resumo = corpo(admin.get("/api/v1/usinas?busca=USN-" + naFazenda))
                .get("itens")
                .get(0);
        assertThat(resumo.get("instituicao").get("id").asLong()).isEqualTo(a);
        assertThat(jdbc.sql("select instituicao_id from usina where id = :id")
                        .param("id", naFazenda)
                        .query(Long.class)
                        .optional())
                .isEmpty();

        // Fazendas: filtro por instituição e pelas que ainda não têm.
        assertThat(ids(corpo(admin.get("/api/v1/fazendas?instituicaoId=" + a)))).containsExactly(fazendaA);
        assertThat(ids(corpo(admin.get(
                        "/api/v1/fazendas?semInstituicao=true&tamanho=100&busca=" + nomeFazenda(admin, fazendaSem)))))
                .containsExactly(fazendaSem);
        assertThat(corpo(admin.get("/api/v1/fazendas/" + fazendaA))
                        .get("instituicao")
                        .get("codigo")
                        .asString())
                .isEqualTo("INS-%04d".formatted(a));

        JsonNode contagens = corpo(admin.get("/api/v1/instituicoes?busca=INS-" + a))
                .get("itens")
                .get(0);
        assertThat(contagens.get("fazendas").asLong()).isEqualTo(1);
        assertThat(contagens.get("usinas").asLong()).isEqualTo(1);
    }

    @Test
    void recusaInstituicaoNaUsinaComFazendaPelaApi() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);
        long fazenda = novaFazenda(admin, a);
        String nome = "Dupla " + marca();

        MockHttpServletResponse criacao =
                admin.post("/api/v1/usinas", Map.of("nome", nome, "fazendaId", fazenda, "instituicaoId", a));
        assertThat(criacao.getStatus()).isEqualTo(422);
        assertThat(codigo(criacao)).isEqualTo("INSTITUICAO_DEFINIDA_PELA_FAZENDA");
        assertThat(corpo(criacao).get("campos").has("instituicaoId")).isTrue();
        assertThat(corpo(admin.get("/api/v1/usinas?busca=" + nome))
                        .get("totalItens")
                        .asLong())
                .isZero();

        long usina = novaUsina(admin, Map.of("fazendaId", fazenda));
        MockHttpServletResponse edicao = admin.put(
                "/api/v1/usinas/" + usina,
                Map.of("versao", 0, "nome", "Editada " + marca(), "fazendaId", fazenda, "instituicaoId", a));
        assertThat(edicao.getStatus()).isEqualTo(422);
        assertThat(codigo(edicao)).isEqualTo("INSTITUICAO_DEFINIDA_PELA_FAZENDA");

        // Instituição inexistente: erro de campo.
        assertThat(corpo(admin.post("/api/v1/usinas", Map.of("nome", "Sem " + marca(), "instituicaoId", 999_999_999)))
                        .get("campos")
                        .has("instituicaoId"))
                .isTrue();
    }

    @Test
    void bancoImpedeFazendaEInstituicaoJuntasNaUsina() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);
        long fazenda = novaFazenda(admin, null);
        long usina = novaUsina(admin, Map.of("fazendaId", fazenda));

        // O MySQL 8.4 aplica o CHECK (erro 3819): nem uma gravação direta escapa da regra.
        assertThatThrownBy(() -> jdbc.sql("update usina set instituicao_id = :i where id = :id")
                        .param("i", a)
                        .param("id", usina)
                        .update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("usina_fazenda_ou_instituicao_ck");
        assertThat(jdbc.sql("select instituicao_id from usina where id = :id")
                        .param("id", usina)
                        .query(Long.class)
                        .optional())
                .isEmpty();
        assertThat(jdbc.sql("select count(*) from information_schema.check_constraints"
                                + " where constraint_schema = database()"
                                + " and constraint_name = 'usina_fazenda_ou_instituicao_ck'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void trocaDaInstituicaoDaFazendaSoSemUcVinculadaEFicaNoHistorico() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);
        long b = novaInstituicao(admin);
        long fazenda = novaFazenda(admin, a);
        long usina = novaUsina(admin, Map.of("fazendaId", fazenda));
        String nome = nomeFazenda(admin, fazenda);

        // Sem vínculo: a troca é livre e vai para o histórico da fazenda e da usina.
        MockHttpServletResponse livre = editarFazenda(admin, fazenda, nome, b);
        assertThat(livre.getStatus()).isEqualTo(200);
        assertThat(corpo(admin.get("/api/v1/usinas/" + usina))
                        .get("instituicao")
                        .get("id")
                        .asLong())
                .isEqualTo(b);
        // O histórico da fazenda reúne também os registros das usinas dela.
        JsonNode registroFazenda =
                registro(corpo(admin.get("/api/v1/fazendas/" + fazenda + "/historico")), "FAZENDA_ALTERADA");
        assertThat(alteracao(registroFazenda, "instituicao").get("antes").asString())
                .isEqualTo(nomeInstituicao(admin, a));
        JsonNode registroUsina = corpo(admin.get("/api/v1/usinas/" + usina + "/historico"))
                .get("itens")
                .get(0);
        assertThat(registroUsina.get("motivo").asString()).contains("FZD-");
        assertThat(alteracao(registroUsina, "instituicao").get("depois").asString())
                .isEqualTo(nomeInstituicao(admin, b));

        // Com UC vinculada, mesmo encerrada, a troca é recusada e nada muda.
        JsonNode vinculo = corpo(vincular(admin, usina, associadoComUc(admin)[1]));
        MockHttpServletResponse bloqueada = editarFazenda(admin, fazenda, nome, a);
        assertThat(bloqueada.getStatus()).isEqualTo(409);
        assertThat(codigo(bloqueada)).isEqualTo("TROCA_DE_INSTITUICAO_BLOQUEADA");
        assertThat(corpo(bloqueada).get("detail").asString()).contains("UCs vinculadas");
        admin.post(
                "/api/v1/usinas/" + usina + "/vinculos/" + vinculo.get("id").asLong() + "/encerramento",
                Map.of("versao", vinculo.get("versao").asLong(), "fim", HOJE.toString(), "motivo", "Encerrado"));
        assertThat(codigo(editarFazenda(admin, fazenda, nome, a))).isEqualTo("TROCA_DE_INSTITUICAO_BLOQUEADA");
        assertThat(codigo(editarFazenda(admin, fazenda, nome, null))).isEqualTo("TROCA_DE_INSTITUICAO_BLOQUEADA");
        assertThat(corpo(admin.get("/api/v1/fazendas/" + fazenda))
                        .get("instituicao")
                        .get("id")
                        .asLong())
                .isEqualTo(b);

        // Definir a primeira instituição de uma fazenda é livre, mesmo com vínculos.
        long semInstituicao = novaFazenda(admin, null);
        long outraUsina = novaUsina(admin, Map.of("fazendaId", semInstituicao));
        vincular(admin, outraUsina, associadoComUc(admin)[1]);
        assertThat(editarFazenda(admin, semInstituicao, nomeFazenda(admin, semInstituicao), a)
                        .getStatus())
                .isEqualTo(200);
    }

    @Test
    void trocaDaInstituicaoDaUsinaSegueAMesmaRegra() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);
        long b = novaInstituicao(admin);
        long fazendaA = novaFazenda(admin, a);
        long fazendaB = novaFazenda(admin, b);

        long livre = novaUsina(admin, Map.of("instituicaoId", a));
        assertThat(editarUsina(admin, livre, Map.of("instituicaoId", b)).getStatus())
                .isEqualTo(200);
        // Mover para a fazenda de outra instituição limpa a instituição direta (fazenda XOR instituição).
        assertThat(editarUsina(admin, livre, Map.of("fazendaId", fazendaA)).getStatus())
                .isEqualTo(200);
        assertThat(jdbc.sql("select instituicao_id from usina where id = :id")
                        .param("id", livre)
                        .query(Long.class)
                        .optional())
                .isEmpty();

        long usada = novaUsina(admin, Map.of("instituicaoId", a));
        vincular(admin, usada, associadoComUc(admin)[1]);
        MockHttpServletResponse direta = editarUsina(admin, usada, Map.of("instituicaoId", b));
        assertThat(direta.getStatus()).isEqualTo(409);
        assertThat(codigo(direta)).isEqualTo("TROCA_DE_INSTITUICAO_BLOQUEADA");
        assertThat(codigo(editarUsina(admin, usada, Map.of("fazendaId", fazendaB))))
                .isEqualTo("TROCA_DE_INSTITUICAO_BLOQUEADA");
        // Retirar a instituição de usina sem fazenda não é aceito: a API exige uma (422), com ou sem vínculo.
        MockHttpServletResponse semInstituicao = editarUsina(admin, usada, Map.of());
        assertThat(semInstituicao.getStatus()).isEqualTo(422);
        assertThat(codigo(semInstituicao)).isEqualTo("INSTITUICAO_OBRIGATORIA");
        // Para a fazenda da mesma instituição a efetiva não muda: permitido.
        assertThat(editarUsina(admin, usada, Map.of("fazendaId", fazendaA)).getStatus())
                .isEqualTo(200);
        assertThat(corpo(admin.get("/api/v1/usinas/" + usada))
                        .get("instituicao")
                        .get("id")
                        .asLong())
                .isEqualTo(a);
    }

    @Test
    void usinaSemFazendaExigeInstituicaoNaCriacaoENaEdicao() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);
        long fazenda = novaFazenda(admin, a);
        String nome = "Órfã " + marca();

        MockHttpServletResponse criacao = admin.post("/api/v1/usinas", Map.of("nome", nome));
        assertThat(criacao.getStatus()).isEqualTo(422);
        assertThat(codigo(criacao)).isEqualTo("INSTITUICAO_OBRIGATORIA");
        assertThat(corpo(criacao).get("detail").asString()).contains("precisa de instituição");
        assertThat(corpo(admin.get("/api/v1/usinas?busca=" + nome))
                        .get("totalItens")
                        .asLong())
                .isZero();

        // Sair da fazenda sem informar a instituição também é recusado; com ela, passa.
        long usina = novaUsina(admin, Map.of("fazendaId", fazenda));
        assertThat(codigo(editarUsina(admin, usina, Map.of()))).isEqualTo("INSTITUICAO_OBRIGATORIA");
        assertThat(editarUsina(admin, usina, Map.of("instituicaoId", a)).getStatus())
                .isEqualTo(200);

        // A usina antiga sem nenhuma das duas é lida normalmente, mas a edição pede uma delas.
        long antiga = usinaAntigaSemInstituicao();
        assertThat(admin.get("/api/v1/usinas/" + antiga).getStatus()).isEqualTo(200);
        assertThat(codigo(editarUsina(admin, antiga, Map.of("cidade", "Terenos"))))
                .isEqualTo("INSTITUICAO_OBRIGATORIA");
    }

    @Test
    void trocasQueNaoMudamAInstituicaoEfetivaSaoLivresMesmoComUcVinculada() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);
        long fazendaA1 = novaFazenda(admin, a);
        long fazendaA2 = novaFazenda(admin, a);
        long usina = novaUsina(admin, Map.of("fazendaId", fazendaA1));
        vincular(admin, usina, associadoComUc(admin)[1]);

        // Entre fazendas da mesma instituição.
        assertThat(editarUsina(admin, usina, Map.of("fazendaId", fazendaA2)).getStatus())
                .isEqualTo(200);
        JsonNode mudanca = corpo(admin.get("/api/v1/usinas/" + usina + "/historico"))
                .get("itens")
                .get(0);
        assertThat(campos(mudanca)).contains("fazenda").doesNotContain("instituicao");

        // Da fazenda de X para sem fazenda com X direta, e de volta: a efetiva continua X.
        assertThat(editarUsina(admin, usina, Map.of("instituicaoId", a)).getStatus())
                .isEqualTo(200);
        JsonNode direta = corpo(admin.get("/api/v1/usinas/" + usina));
        assertThat(direta.get("instituicao").get("id").asLong()).isEqualTo(a);
        assertThat(direta.get("instituicaoPelaFazenda").asBoolean()).isFalse();
        assertThat(editarUsina(admin, usina, Map.of("fazendaId", fazendaA1)).getStatus())
                .isEqualTo(200);
        assertThat(corpo(admin.get("/api/v1/usinas/" + usina))
                        .get("instituicaoPelaFazenda")
                        .asBoolean())
                .isTrue();
    }

    @Test
    void retirarAInstituicaoDaFazendaSegueARegraDaTrocaEFicaNoHistorico() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);
        long livre = novaFazenda(admin, a);
        long usinaLivre = novaUsina(admin, Map.of("fazendaId", livre));

        // Sem vínculo: retirar é permitido e registrado na fazenda e na usina.
        assertThat(editarFazenda(admin, livre, nomeFazenda(admin, livre), null).getStatus())
                .isEqualTo(200);
        JsonNode naFazenda = alteracao(
                registro(corpo(admin.get("/api/v1/fazendas/" + livre + "/historico")), "FAZENDA_ALTERADA"),
                "instituicao");
        assertThat(naFazenda.get("antes").asString()).isEqualTo(nomeInstituicao(admin, a));
        assertThat(naFazenda.get("depois").isNull()).isTrue();
        JsonNode naUsina = alteracao(
                corpo(admin.get("/api/v1/usinas/" + usinaLivre + "/historico"))
                        .get("itens")
                        .get(0),
                "instituicao");
        assertThat(naUsina.get("antes").asString()).isEqualTo(nomeInstituicao(admin, a));

        // Com UC vinculada: 409 e nada muda.
        long usada = novaFazenda(admin, a);
        vincular(admin, novaUsina(admin, Map.of("fazendaId", usada)), associadoComUc(admin)[1]);
        MockHttpServletResponse bloqueada = editarFazenda(admin, usada, nomeFazenda(admin, usada), null);
        assertThat(bloqueada.getStatus()).isEqualTo(409);
        assertThat(codigo(bloqueada)).isEqualTo("TROCA_DE_INSTITUICAO_BLOQUEADA");
        assertThat(corpo(admin.get("/api/v1/fazendas/" + usada))
                        .get("instituicao")
                        .get("id")
                        .asLong())
                .isEqualTo(a);
    }

    @Test
    void primeiraAtribuicaoELivreEFicaNoHistorico() {
        Navegador admin = administrador();
        long a = novaInstituicao(admin);

        // Fazenda sem instituição, com UC vinculada numa usina dela.
        long fazenda = novaFazenda(admin, null);
        long usinaDaFazenda = novaUsina(admin, Map.of("fazendaId", fazenda));
        vincular(admin, usinaDaFazenda, associadoComUc(admin)[1]);
        assertThat(editarFazenda(admin, fazenda, nomeFazenda(admin, fazenda), a).getStatus())
                .isEqualTo(200);
        JsonNode naFazenda = alteracao(
                registro(corpo(admin.get("/api/v1/fazendas/" + fazenda + "/historico")), "FAZENDA_ALTERADA"),
                "instituicao");
        assertThat(naFazenda.get("antes").isNull()).isTrue();
        assertThat(naFazenda.get("depois").asString()).isEqualTo(nomeInstituicao(admin, a));

        // Usina antiga sem fazenda nem instituição, com UC vinculada.
        long antiga = usinaAntigaSemInstituicao();
        vincular(admin, antiga, associadoComUc(admin)[1]);
        assertThat(editarUsina(admin, antiga, Map.of("instituicaoId", a)).getStatus())
                .isEqualTo(200);
        JsonNode naUsina = alteracao(
                corpo(admin.get("/api/v1/usinas/" + antiga + "/historico"))
                        .get("itens")
                        .get(0),
                "instituicao");
        assertThat(naUsina.get("antes").isNull()).isTrue();
        assertThat(naUsina.get("depois").asString()).isEqualTo(nomeInstituicao(admin, a));
    }

    @Test
    void inativacaoExigeInstituicaoSemFazendaNemUsinaEInativaNaoPodeSerEscolhida() {
        Navegador admin = administrador();
        long comFazenda = novaInstituicao(admin);
        long fazenda = novaFazenda(admin, comFazenda);
        long comUsina = novaInstituicao(admin);
        novaUsina(admin, Map.of("instituicaoId", comUsina));

        MockHttpServletResponse emUso = inativar(admin, comFazenda);
        assertThat(emUso.getStatus()).isEqualTo(409);
        assertThat(codigo(emUso)).isEqualTo("INSTITUICAO_EM_USO");
        assertThat(corpo(emUso).get("fazendas").asLong()).isEqualTo(1);
        assertThat(corpo(inativar(admin, comUsina)).get("usinasSemFazenda").asLong())
                .isEqualTo(1);

        // Sem a fazenda, a inativação passa; o nome continua no histórico da fazenda.
        String nomeAntigo = nomeInstituicao(admin, comFazenda);
        long nova = novaInstituicao(admin);
        assertThat(editarFazenda(admin, fazenda, nomeFazenda(admin, fazenda), nova)
                        .getStatus())
                .isEqualTo(200);
        MockHttpServletResponse inativada = inativar(admin, comFazenda);
        assertThat(inativada.getStatus()).isEqualTo(200);
        assertThat(corpo(inativada).get("ativa").asBoolean()).isFalse();
        assertThat(alteracao(
                                registro(
                                        corpo(admin.get("/api/v1/fazendas/" + fazenda + "/historico")),
                                        "FAZENDA_ALTERADA"),
                                "instituicao")
                        .get("antes")
                        .asString())
                .isEqualTo(nomeAntigo);

        // Inativa: fora da lista padrão e recusada em fazenda e usina.
        assertThat(ids(corpo(admin.get("/api/v1/instituicoes?busca=INS-" + comFazenda))))
                .isEmpty();
        assertThat(ids(corpo(admin.get("/api/v1/instituicoes?situacao=INATIVAS&busca=INS-" + comFazenda))))
                .containsExactly(comFazenda);
        MockHttpServletResponse escolhida =
                admin.post("/api/v1/fazendas", Map.of("nome", "Fazenda " + marca(), "instituicaoId", comFazenda));
        assertThat(escolhida.getStatus()).isEqualTo(400);
        assertThat(corpo(escolhida).get("campos").get("instituicaoId").asString())
                .contains("inativa");
        assertThat(corpo(admin.post("/api/v1/usinas", Map.of("nome", "U " + marca(), "instituicaoId", comFazenda)))
                        .get("campos")
                        .has("instituicaoId"))
                .isTrue();

        long versao = corpo(admin.get("/api/v1/instituicoes/" + comFazenda))
                .get("versao")
                .asLong();
        MockHttpServletResponse reativada =
                admin.post("/api/v1/instituicoes/" + comFazenda + "/reativacao", Map.of("versao", versao));
        assertThat(corpo(reativada).get("ativa").asBoolean()).isTrue();
        assertThat(acoes(corpo(admin.get("/api/v1/instituicoes/" + comFazenda + "/historico"))))
                .startsWith("INSTITUICAO_REATIVADA", "INSTITUICAO_INATIVADA");
    }

    @Test
    void opcoesServemAQuemTrabalhaComUsinasSemPermissaoDeInstituicoes() {
        Navegador admin = administrador();
        long ativa = novaInstituicao(admin);
        long inativa = novaInstituicao(admin);
        inativar(admin, inativa);

        for (Permissao permissao :
                List.of(Permissao.USINAS_CONSULTAR, Permissao.USINAS_CADASTRAR, Permissao.USINAS_EDITAR)) {
            Navegador usuario = comPermissoes(permissao);
            assertThat(usuario.get("/api/v1/instituicoes/opcoes").getStatus())
                    .as(permissao.name())
                    .isEqualTo(200);
            assertThat(usuario.get("/api/v1/instituicoes").getStatus()).isEqualTo(403);
        }

        // Para escolher: só ativas, com id, nome e situação. Para filtrar: também as inativas.
        Navegador cadastra = comPermissoes(Permissao.USINAS_CADASTRAR);
        JsonNode paraEscolher = corpo(cadastra.get("/api/v1/instituicoes/opcoes"));
        List<Long> escolhiveis = new ArrayList<>();
        paraEscolher.forEach(o -> escolhiveis.add(o.get("id").asLong()));
        assertThat(escolhiveis).contains(ativa).doesNotContain(inativa);
        JsonNode primeira = paraEscolher.get(0);
        assertThat(primeira.has("nome") && primeira.has("ativa")).isTrue();
        assertThat(primeira.has("fazendas")).isFalse();
        List<Long> filtraveis = new ArrayList<>();
        corpo(cadastra.get("/api/v1/instituicoes/opcoes?incluirInativas=true"))
                .forEach(o -> filtraveis.add(o.get("id").asLong()));
        assertThat(filtraveis).contains(ativa, inativa);

        // Usuário só com permissão de usinas cadastra usina sem fazenda escolhendo a instituição.
        assertThat(cadastra.post("/api/v1/usinas", Map.of("nome", "Parcial " + marca(), "instituicaoId", ativa))
                        .getStatus())
                .isEqualTo(201);

        assertThat(new Navegador(mvc, json).get("/api/v1/instituicoes/opcoes").getStatus())
                .isEqualTo(401);
        assertThat(comPermissoes(Permissao.ASSOCIADOS_CONSULTAR)
                        .get("/api/v1/instituicoes/opcoes")
                        .getStatus())
                .isEqualTo(403);
    }

    @Test
    void rotasExigemSessaoEAPermissaoDeCadaOperacao() {
        Navegador admin = administrador();
        long id = novaInstituicao(admin);
        Navegador anonimo = new Navegador(mvc, json);
        assertThat(anonimo.get("/api/v1/instituicoes").getStatus()).isEqualTo(401);
        assertThat(anonimo.post("/api/v1/instituicoes", Map.of("nome", "X")).getStatus())
                .isEqualTo(401);

        Navegador consulta = comPermissoes(Permissao.INSTITUICOES_CONSULTAR);
        assertThat(consulta.get("/api/v1/instituicoes").getStatus()).isEqualTo(200);
        assertThat(consulta.get("/api/v1/instituicoes/" + id).getStatus()).isEqualTo(200);
        assertThat(consulta.post("/api/v1/instituicoes", Map.of("nome", "Sem permissão " + marca()))
                        .getStatus())
                .isEqualTo(403);
        assertThat(consulta.get("/api/v1/instituicoes/" + id + "/historico").getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.USINAS_CONSULTAR)
                        .get("/api/v1/instituicoes")
                        .getStatus())
                .isEqualTo(403);

        assertThat(comPermissoes(Permissao.INSTITUICOES_CADASTRAR)
                        .post("/api/v1/instituicoes", Map.of("nome", "Parcial " + marca()))
                        .getStatus())
                .isEqualTo(201);
        Navegador edicao = comPermissoes(Permissao.INSTITUICOES_EDITAR);
        assertThat(edicao.put("/api/v1/instituicoes/" + id, Map.of("versao", 0, "nome", "Renomeada " + marca()))
                        .getStatus())
                .isEqualTo(200);
        assertThat(edicao.post("/api/v1/instituicoes/" + id + "/inativacao", Map.of("versao", 1))
                        .getStatus())
                .isEqualTo(403);
        assertThat(comPermissoes(Permissao.INSTITUICOES_ALTERAR_SITUACAO)
                        .post("/api/v1/instituicoes/" + id + "/inativacao", Map.of("versao", 1))
                        .getStatus())
                .isEqualTo(200);
        assertThat(comPermissoes(Permissao.USINAS_CONSULTAR_HISTORICO)
                        .get("/api/v1/instituicoes/" + id + "/historico")
                        .getStatus())
                .isEqualTo(200);
        // Rota sem regra explícita é negada mesmo para o administrador.
        assertThat(admin.patch("/api/v1/instituicoes/" + id, Map.of()).getStatus())
                .isEqualTo(403);
    }

    // ---------------------------------------------------------------- apoio

    private long novaInstituicao(Navegador admin) {
        MockHttpServletResponse resposta = admin.post("/api/v1/instituicoes", Map.of("nome", "Instituição " + marca()));
        assertThat(resposta.getStatus()).isEqualTo(201);
        return corpo(resposta).get("id").asLong();
    }

    private long novaFazenda(Navegador admin, Long instituicaoId) {
        Map<String, Object> corpo = new HashMap<>(Map.of("nome", "Fazenda " + marca()));
        if (instituicaoId != null) {
            corpo.put("instituicaoId", instituicaoId);
        }
        MockHttpServletResponse resposta = admin.post("/api/v1/fazendas", corpo);
        assertThat(resposta.getStatus()).isEqualTo(201);
        return corpo(resposta).get("id").asLong();
    }

    private long novaUsina(Navegador admin, Map<String, Object> extras) {
        Map<String, Object> corpo = new HashMap<>(extras);
        corpo.put("nome", "Usina " + marca());
        MockHttpServletResponse resposta = admin.post("/api/v1/usinas", corpo);
        assertThat(resposta.getStatus()).isEqualTo(201);
        return corpo(resposta).get("id").asLong();
    }

    /** Usina gravada antes da regra, sem fazenda nem instituição (só o banco permite criar assim). */
    private long usinaAntigaSemInstituicao() {
        long autor = criarAtivo(emailUnico("legado")).getId();
        String nome = "Antiga " + marca();
        jdbc.sql("insert into usina (nome, chave_nome, criado_em, criado_por, atualizado_em, atualizado_por)"
                        + " values (:nome, :chave, now(6), :autor, now(6), :autor)")
                .param("nome", nome)
                .param("chave", nome.toLowerCase())
                .param("autor", autor)
                .update();
        return jdbc.sql("select id from usina where nome = :nome")
                .param("nome", nome)
                .query(Long.class)
                .single();
    }

    private static List<String> campos(JsonNode registro) {
        List<String> campos = new ArrayList<>();
        registro.get("alteracoes").forEach(a -> campos.add(a.get("campo").asString()));
        return campos;
    }

    private MockHttpServletResponse editarFazenda(Navegador admin, long id, String nome, Long instituicaoId) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put(
                "versao",
                corpo(admin.get("/api/v1/fazendas/" + id)).get("versao").asLong());
        corpo.put("nome", nome);
        corpo.put("instituicaoId", instituicaoId);
        return admin.put("/api/v1/fazendas/" + id, corpo);
    }

    /** Edita a usina mantendo o nome; {@code dados} substitui fazenda e instituição (PUT completo). */
    private MockHttpServletResponse editarUsina(Navegador admin, long id, Map<String, Object> dados) {
        JsonNode atual = corpo(admin.get("/api/v1/usinas/" + id));
        Map<String, Object> corpo = new HashMap<>(dados);
        corpo.put("versao", atual.get("versao").asLong());
        corpo.put("nome", atual.get("nome").asString());
        return admin.put("/api/v1/usinas/" + id, corpo);
    }

    private MockHttpServletResponse inativar(Navegador admin, long id) {
        long versao =
                corpo(admin.get("/api/v1/instituicoes/" + id)).get("versao").asLong();
        return admin.post("/api/v1/instituicoes/" + id + "/inativacao", Map.of("versao", versao));
    }

    private MockHttpServletResponse vincular(Navegador admin, long usina, long uc) {
        return admin.post("/api/v1/usinas/" + usina + "/vinculos", Map.of("ucId", uc, "inicio", HOJE.toString()));
    }

    private String nomeFazenda(Navegador admin, long id) {
        return corpo(admin.get("/api/v1/fazendas/" + id)).get("nome").asString();
    }

    private String nomeInstituicao(Navegador admin, long id) {
        return corpo(admin.get("/api/v1/instituicoes/" + id)).get("nome").asString();
    }

    private static JsonNode registro(JsonNode pagina, String acao) {
        for (JsonNode r : pagina.get("itens")) {
            if (r.get("acao").asString().equals(acao)) {
                return r;
            }
        }
        throw new AssertionError("Sem registro " + acao + " em " + pagina);
    }

    private static JsonNode alteracao(JsonNode registro, String campo) {
        for (JsonNode a : registro.get("alteracoes")) {
            if (a.get("campo").asString().equals(campo)) {
                return a;
            }
        }
        throw new AssertionError("Sem alteração de " + campo + " em " + registro);
    }

    private static List<Long> ids(JsonNode pagina) {
        List<Long> ids = new ArrayList<>();
        pagina.get("itens").forEach(i -> ids.add(i.get("id").asLong()));
        return ids;
    }

    private static List<String> acoes(JsonNode pagina) {
        List<String> acoes = new ArrayList<>();
        pagina.get("itens").forEach(r -> acoes.add(r.get("acao").asString()));
        return acoes;
    }

    private static String marca() {
        return "T" + UUID.randomUUID().toString().substring(0, 8);
    }
}

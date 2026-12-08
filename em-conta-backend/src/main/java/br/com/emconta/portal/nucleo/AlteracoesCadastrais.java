package br.com.emconta.portal.nucleo;

import br.com.emconta.associados.ClienteAssociados;
import br.com.emconta.associados.ClienteAssociados.CampoAlteravel;
import br.com.emconta.associados.PendenciasAssociados;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Pedido de alteração cadastral pelo cliente (RN-APP-06). Nada é alterado direto: o pedido fica registrado com o
 * valor atual e o pedido de cada campo, abre uma pendência CADASTRO para a equipe (regra ALTERACAO_CLIENTE) e
 * entra na trilha da conta. A equipe confere, altera pela ficha do associado e resolve a pendência.
 */
@Service
public class AlteracoesCadastrais {

    public static final int MAXIMO_VALOR = 200;

    private final JdbcClient jdbc;
    private final ClienteAssociados associados;
    private final PendenciasAssociados pendencias;
    private final AuditoriaCliente auditoria;
    private final JsonMapper json;
    private final Clock clock;

    AlteracoesCadastrais(
            JdbcClient jdbc,
            ClienteAssociados associados,
            PendenciasAssociados pendencias,
            AuditoriaCliente auditoria,
            JsonMapper json,
            Clock clock) {
        this.jdbc = jdbc;
        this.associados = associados;
        this.pendencias = pendencias;
        this.auditoria = auditoria;
        this.json = json;
        this.clock = clock;
    }

    public record Alteracao(String campo, String valorAtual, String valorPedido) {}

    public record Pedido(
            long id, long contaId, List<Alteracao> alteracoes, String observacao, String situacao, Instant criadoEm) {}

    @Transactional
    public Pedido solicitar(long conta, long associado, Map<CampoAlteravel, String> pedidos, String observacao) {
        if (pedidos == null || pedidos.isEmpty()) {
            throw FalhaCliente.campoInvalido("alteracoes", "Informe pelo menos um campo a alterar.");
        }
        String obs = observacao == null || observacao.isBlank() ? null : observacao.strip();
        if (obs != null && obs.length() > 500) {
            throw FalhaCliente.campoInvalido("observacao", "Use no máximo 500 caracteres na observação.");
        }
        Map<CampoAlteravel, String> atuais = associados.valoresAtuais(associado);
        List<Alteracao> alteracoes = new ArrayList<>();
        for (Map.Entry<CampoAlteravel, String> p : pedidos.entrySet()) {
            String valor = p.getValue() == null ? "" : p.getValue().strip();
            if (valor.length() > MAXIMO_VALOR) {
                throw FalhaCliente.campoInvalido(
                        "alteracoes", "Use no máximo " + MAXIMO_VALOR + " caracteres em " + p.getKey() + ".");
            }
            String atual = atuais.get(p.getKey());
            if (!Objects.equals(atual == null ? "" : atual, valor)) {
                alteracoes.add(new Alteracao(p.getKey().name(), atual, valor.isEmpty() ? null : valor));
            }
        }
        if (alteracoes.isEmpty()) {
            throw FalhaCliente.campoInvalido("alteracoes", "Os valores pedidos são iguais aos do cadastro.");
        }
        Instant agora = clock.instant();
        jdbc.sql("insert into cliente_alteracao_cadastral (associado_id, conta_id, alteracoes, observacao, criada_em)"
                        + " values (:a, :c, :alt, :obs, :agora)")
                .param("a", associado)
                .param("c", conta)
                .param("alt", json.writeValueAsString(alteracoes))
                .param("obs", obs)
                .param("agora", Timestamp.from(agora))
                .update();
        long id = jdbc.sql("select max(id) from cliente_alteracao_cadastral where associado_id = :a and conta_id = :c")
                .param("a", associado)
                .param("c", conta)
                .query(Long.class)
                .single();
        String campos = alteracoes.stream().map(Alteracao::campo).collect(Collectors.joining(", "));
        long pendencia = pendencias.alteracaoSolicitadaPeloCliente(
                associado, "APP-" + id, "Pedido de alteração cadastral pelo app (" + campos + ")");
        jdbc.sql("update cliente_alteracao_cadastral set pendencia_id = :p where id = :id")
                .param("p", pendencia > 0 ? pendencia : null)
                .param("id", id)
                .update();
        auditoria.registrar(conta, associado, "ALTERACAO_CADASTRAL_SOLICITADA", "pedido " + id, campos);
        return obter(associado, id);
    }

    public List<Pedido> listar(long associado) {
        return jdbc.sql(SELECT + " where a.associado_id = :a order by a.criada_em desc, a.id desc limit 100")
                .param("a", associado)
                .query((rs, n) -> pedido(rs))
                .list();
    }

    private Pedido obter(long associado, long id) {
        return jdbc.sql(SELECT + " where a.associado_id = :a and a.id = :id")
                .param("a", associado)
                .param("id", id)
                .query((rs, n) -> pedido(rs))
                .single();
    }

    private static final String SELECT = "select a.id, a.conta_id, a.alteracoes, a.observacao, a.criada_em,"
            + " coalesce(p.situacao, 'ABERTA') as situacao from cliente_alteracao_cadastral a"
            + " left join pendencia p on p.id = a.pendencia_id";

    private Pedido pedido(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Pedido(
                rs.getLong("id"),
                rs.getLong("conta_id"),
                json.readValue(rs.getString("alteracoes"), new TypeReference<List<Alteracao>>() {}),
                rs.getString("observacao"),
                "RESOLVIDA".equals(rs.getString("situacao")) ? "CONCLUIDO" : "EM_ANALISE",
                rs.getTimestamp("criada_em").toInstant());
    }
}

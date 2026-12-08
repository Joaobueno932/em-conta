package br.com.emconta.contratos;

import br.com.emconta.integracoes.ArmazenamentoObjetos;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * API pública dos contratos para a API do cliente (RN-APP-02). O cliente vê os contratos do associado que já
 * foram enviados para assinatura (RASCUNHO é interno: o envio falhou e nada chegou a ele), com a situação e a
 * trilha pertinente: envio, assinaturas, recusa, conclusão e cancelamento. Lembretes, falhas de envio e
 * detalhes internos ficam de fora.
 */
@Component
public class ContratosCliente {

    /** Eventos da trilha que o cliente vê. */
    static final Set<String> EVENTOS_VISIVEIS = Set.of("ENVIADO", "ASSINADO", "RECUSADO", "CONCLUIDO", "CANCELADO");

    private final JdbcClient jdbc;
    private final ArmazenamentoObjetos armazenamento;

    ContratosCliente(JdbcClient jdbc, ArmazenamentoObjetos armazenamento) {
        this.jdbc = jdbc;
        this.armazenamento = armazenamento;
    }

    public record Contrato(
            long id,
            String tipo,
            String modelo,
            String situacao,
            Instant enviadoEm,
            Instant concluidoEm,
            Instant canceladoEm,
            List<String> ucs) {}

    public record Evento(String tipo, Instant ocorridoEm) {}

    @Transactional(readOnly = true)
    public List<Contrato> listar(long associado) {
        return jdbc.sql(
                        SELECT
                                + " where c.associado_id = :a and c.situacao <> 'RASCUNHO' order by c.criado_em desc, c.id desc")
                .param("a", associado)
                .query((rs, n) -> contrato(rs))
                .list();
    }

    @Transactional(readOnly = true)
    public Optional<Contrato> obter(long associado, long id) {
        return jdbc.sql(SELECT + " where c.id = :id and c.associado_id = :a and c.situacao <> 'RASCUNHO'")
                .param("id", id)
                .param("a", associado)
                .query((rs, n) -> contrato(rs))
                .optional();
    }

    @Transactional(readOnly = true)
    public List<Evento> eventos(long associado, long id) {
        if (obter(associado, id).isEmpty()) {
            return List.of();
        }
        return jdbc
                .sql("select tipo, ocorrido_em from contrato_evento where contrato_id = :id order by ocorrido_em, id")
                .param("id", id)
                .query((rs, n) -> new Evento(rs.getString(1), rs.getTimestamp(2).toInstant()))
                .list()
                .stream()
                .filter(e -> EVENTOS_VISIVEIS.contains(e.tipo()))
                .toList();
    }

    /** PDF do contrato do associado; vazio se não é dele, é rascunho ou o arquivo não está no armazenamento. */
    public Optional<byte[]> documento(long associado, long id) {
        Optional<String> chave = jdbc.sql("select documento_chave from contrato where id = :id and associado_id = :a"
                        + " and situacao <> 'RASCUNHO'")
                .param("id", id)
                .param("a", associado)
                .query(String.class)
                .optional();
        if (chave.isEmpty()) {
            return Optional.empty();
        }
        Optional<ArmazenamentoObjetos.Objeto> objeto = armazenamento.abrir(chave.get(), null);
        if (objeto.isEmpty()) {
            return Optional.empty();
        }
        try (ArmazenamentoObjetos.Objeto o = objeto.get()) {
            return Optional.of(o.conteudo().readAllBytes());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final String SELECT = "select c.id, c.tipo, c.modelo_nome, c.situacao, c.enviado_em, c.concluido_em,"
            + " c.cancelado_em, (select group_concat(u.numero order by u.numero separator ',') from contrato_uc cu"
            + " join unidade_consumidora u on u.id = cu.uc_id where cu.contrato_id = c.id) as ucs from contrato c";

    private static Contrato contrato(java.sql.ResultSet rs) throws java.sql.SQLException {
        String ucs = rs.getString("ucs");
        return new Contrato(
                rs.getLong("id"),
                rs.getString("tipo"),
                rs.getString("modelo_nome"),
                rs.getString("situacao"),
                instante(rs.getTimestamp("enviado_em")),
                instante(rs.getTimestamp("concluido_em")),
                instante(rs.getTimestamp("cancelado_em")),
                ucs == null ? List.of() : List.of(ucs.split(",")));
    }

    private static Instant instante(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}

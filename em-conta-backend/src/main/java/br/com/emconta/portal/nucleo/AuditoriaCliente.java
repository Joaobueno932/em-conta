package br.com.emconta.portal.nucleo;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Trilha da API do cliente: tudo o que a conta (a pessoa) faz, com o associado ativo. Somente inclusão. O
 * detalhe nunca leva senha, token, código, documento completo ou conteúdo de mensagem.
 */
@Component
public class AuditoriaCliente {

    private final JdbcClient jdbc;
    private final Clock clock;

    AuditoriaCliente(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void registrar(Long conta, Long associado, String acao, String referencia, String detalhe) {
        jdbc.sql("insert into cliente_auditoria (conta_id, associado_id, acao, referencia, detalhe, ocorrido_em)"
                        + " values (:conta, :associado, :acao, :referencia, :detalhe, :agora)")
                .param("conta", conta)
                .param("associado", associado)
                .param("acao", acao)
                .param("referencia", truncar(referencia, 60))
                .param("detalhe", truncar(detalhe, 300))
                .param("agora", Timestamp.from(clock.instant()))
                .update();
    }

    public record Registro(
            long id,
            Long contaId,
            Long associadoId,
            String acao,
            String referencia,
            String detalhe,
            Instant ocorridoEm) {}

    /** Trilha do associado (para a equipe), da mais recente. */
    public List<Registro> doAssociado(long associado, int limite) {
        return jdbc.sql(
                        "select id, conta_id, associado_id, acao, referencia, detalhe, ocorrido_em from cliente_auditoria"
                                + " where associado_id = :a order by ocorrido_em desc, id desc limit :limite")
                .param("a", associado)
                .param("limite", limite)
                .query((rs, n) -> new Registro(
                        rs.getLong(1),
                        rs.getObject(2, Long.class),
                        rs.getObject(3, Long.class),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getString(6),
                        rs.getTimestamp(7).toInstant()))
                .list();
    }

    private static String truncar(String valor, int maximo) {
        return valor == null || valor.length() <= maximo ? valor : valor.substring(0, maximo);
    }
}

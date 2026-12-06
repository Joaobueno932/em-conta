package br.com.emconta.notificacoes.nucleo;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notificações de cada usuário. Cada um só lê e marca as próprias: ler uma notificação de outra pessoa responde
 * como inexistente.
 */
@Service
public class Notificacoes {

    public record Nova(
            long usuarioId, String tipo, String titulo, String detalhe, String referenciaTipo, Long referenciaId) {}

    public record Notificacao(
            long id,
            String tipo,
            String titulo,
            String detalhe,
            String referenciaTipo,
            Long referenciaId,
            Instant criadaEm,
            Instant lidaEm) {}

    private final JdbcClient jdbc;
    private final Clock clock;

    Notificacoes(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public void registrar(Nova nova) {
        jdbc.sql("insert into notificacao (usuario_id, tipo, titulo, detalhe, referencia_tipo, referencia_id,"
                        + " criada_em) values (:usuario, :tipo, :titulo, :detalhe, :refTipo, :refId, :agora)")
                .param("usuario", nova.usuarioId())
                .param("tipo", nova.tipo())
                .param("titulo", limitar(nova.titulo(), 150))
                .param("detalhe", limitar(nova.detalhe(), 300))
                .param("refTipo", nova.referenciaTipo())
                .param("refId", nova.referenciaId())
                .param("agora", Timestamp.from(clock.instant()))
                .update();
    }

    @Transactional(readOnly = true)
    public Page<Notificacao> listar(long usuarioId, boolean soNaoLidas, int pagina, int tamanho) {
        String where = " where usuario_id = :usuario" + (soNaoLidas ? " and lida_em is null" : "");
        long total = jdbc.sql("select count(*) from notificacao" + where)
                .param("usuario", usuarioId)
                .query(Long.class)
                .single();
        List<Notificacao> itens = jdbc.sql("select * from notificacao" + where
                        + " order by criada_em desc, id desc limit :limite offset :deslocamento")
                .param("usuario", usuarioId)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query((rs, linha) -> new Notificacao(
                        rs.getLong("id"),
                        rs.getString("tipo"),
                        rs.getString("titulo"),
                        rs.getString("detalhe"),
                        rs.getString("referencia_tipo"),
                        (Long) rs.getObject("referencia_id", Long.class),
                        rs.getTimestamp("criada_em").toInstant(),
                        rs.getTimestamp("lida_em") == null
                                ? null
                                : rs.getTimestamp("lida_em").toInstant()))
                .list();
        return new PageImpl<>(itens, PageRequest.of(pagina, tamanho), total);
    }

    @Transactional(readOnly = true)
    public long naoLidas(long usuarioId) {
        return jdbc.sql("select count(*) from notificacao where usuario_id = :usuario and lida_em is null")
                .param("usuario", usuarioId)
                .query(Long.class)
                .single();
    }

    /** Marca como lida; repetir não muda o instante da primeira leitura. Falso se não for do usuário. */
    @Transactional
    public boolean marcarLida(long usuarioId, long id) {
        int alteradas = jdbc.sql("update notificacao set lida_em = coalesce(lida_em, :agora)"
                        + " where id = :id and usuario_id = :usuario")
                .param("agora", Timestamp.from(clock.instant()))
                .param("id", id)
                .param("usuario", usuarioId)
                .update();
        return alteradas > 0;
    }

    @Transactional
    public int marcarTodas(long usuarioId) {
        return jdbc.sql("update notificacao set lida_em = :agora where usuario_id = :usuario and lida_em is null")
                .param("agora", Timestamp.from(clock.instant()))
                .param("usuario", usuarioId)
                .update();
    }

    private static String limitar(String texto, int maximo) {
        return texto == null || texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }
}

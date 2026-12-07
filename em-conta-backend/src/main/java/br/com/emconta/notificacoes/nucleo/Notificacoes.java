package br.com.emconta.notificacoes.nucleo;

import br.com.emconta.notificacoes.TipoNotificacao;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notificações de cada usuário. Cada um só lê e marca as próprias: ler uma notificação de outra pessoa responde
 * como inexistente. Cada pessoa liga ou desliga os tipos ({@link TipoNotificacao}); sem escolha, o tipo está ligado,
 * e os obrigatórios (menção e atribuição) não desligam. Desligar não apaga as que já existem.
 */
@Service
public class Notificacoes {

    public record Nova(
            long usuarioId,
            TipoNotificacao tipo,
            String titulo,
            String detalhe,
            String referenciaTipo,
            Long referenciaId) {}

    public record Preferencia(TipoNotificacao tipo, boolean ativa) {}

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

    /** Registra, salvo se o destinatário desligou o tipo. Verdadeiro se registrou. */
    @Transactional
    public boolean registrar(Nova nova) {
        if (!nova.tipo().obrigatoria() && !ativa(nova.usuarioId(), nova.tipo())) {
            return false;
        }
        jdbc.sql("insert into notificacao (usuario_id, tipo, titulo, detalhe, referencia_tipo, referencia_id,"
                        + " criada_em) values (:usuario, :tipo, :titulo, :detalhe, :refTipo, :refId, :agora)")
                .param("usuario", nova.usuarioId())
                .param("tipo", nova.tipo().name())
                .param("titulo", limitar(nova.titulo(), 150))
                .param("detalhe", limitar(nova.detalhe(), 300))
                .param("refTipo", nova.referenciaTipo())
                .param("refId", nova.referenciaId())
                .param("agora", Timestamp.from(clock.instant()))
                .update();
        return true;
    }

    private boolean ativa(long usuario, TipoNotificacao tipo) {
        return jdbc.sql("select ativa from notificacao_preferencia where usuario_id = :u and tipo = :t")
                .param("u", usuario)
                .param("t", tipo.name())
                .query(Boolean.class)
                .optional()
                .orElse(true);
    }

    @Transactional(readOnly = true)
    public List<Preferencia> preferencias(long usuario) {
        Map<String, Boolean> escolhas = jdbc
                .sql("select tipo, ativa from notificacao_preferencia where usuario_id = :u")
                .param("u", usuario)
                .query((rs, linha) -> Map.entry(rs.getString("tipo"), rs.getBoolean("ativa")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return Arrays.stream(TipoNotificacao.values())
                .map(t -> new Preferencia(t, t.obrigatoria() || escolhas.getOrDefault(t.name(), true)))
                .toList();
    }

    /** Falso quando o tipo é obrigatório e pediram para desligar. */
    @Transactional
    public boolean definirPreferencia(long usuario, TipoNotificacao tipo, boolean ativa) {
        if (tipo.obrigatoria() && !ativa) {
            return false;
        }
        jdbc.sql("insert into notificacao_preferencia (usuario_id, tipo, ativa, atualizado_em)"
                        + " values (:u, :t, :ativa, :agora) on duplicate key update ativa = values(ativa),"
                        + " atualizado_em = values(atualizado_em)")
                .param("u", usuario)
                .param("t", tipo.name())
                .param("ativa", ativa)
                .param("agora", Timestamp.from(clock.instant()))
                .update();
        return true;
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

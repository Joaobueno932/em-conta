package br.com.emconta.acesso.auditoria;

import br.com.emconta.plataforma.auditoria.FonteAuditoria;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Auditoria de segurança como fonte da auditoria unificada. A referência é o usuário alvo (quando há); os detalhes
 * já são gravados sem senha, token, hash ou cookie. IP não sai daqui. Sem filtro por área.
 */
@Component
class FonteAuditoriaSeguranca implements FonteAuditoria {

    private final JdbcClient jdbc;

    FonteAuditoriaSeguranca(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Tipo tipo() {
        return Tipo.SEGURANCA;
    }

    @Override
    @Transactional(readOnly = true)
    public long contar(Filtro filtro) {
        Map<String, Object> params = new HashMap<>();
        return jdbc.sql("select count(*) from auditoria_seguranca a" + where(filtro, params))
                .params(params)
                .query(Long.class)
                .single();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Registro> recentes(Filtro filtro, int limite) {
        Map<String, Object> params = new HashMap<>();
        return jdbc.sql("select a.*, u.nome alvo_nome from auditoria_seguranca a"
                        + " left join usuario u on u.id = a.alvo_usuario_id" + where(filtro, params)
                        + " order by a.ocorrido_em desc, a.id desc limit :limite")
                .params(params)
                .param("limite", limite)
                .query((rs, linha) -> {
                    Long alvo = rs.getObject("alvo_usuario_id", Long.class);
                    return new Registro(
                            Tipo.SEGURANCA,
                            rs.getLong("id"),
                            rs.getTimestamp("ocorrido_em").toInstant(),
                            rs.getObject("ator_usuario_id", Long.class),
                            "SEGURANCA",
                            rs.getString("tipo"),
                            alvo == null ? null : "USUARIO:" + alvo,
                            rs.getString("alvo_nome"),
                            null,
                            null,
                            null,
                            null,
                            rs.getString("detalhes"));
                })
                .list();
    }

    private static String where(Filtro filtro, Map<String, Object> params) {
        List<String> condicoes = new ArrayList<>();
        if (filtro.area() != null && !"SEGURANCA".equals(filtro.area())) {
            condicoes.add("1 = 0");
        }
        if (filtro.autorId() != null) {
            condicoes.add("a.ator_usuario_id = :autor");
            params.put("autor", filtro.autorId());
        }
        if (filtro.desde() != null) {
            condicoes.add("a.ocorrido_em >= :desde");
            params.put("desde", Timestamp.from(filtro.desde()));
        }
        if (filtro.ate() != null) {
            condicoes.add("a.ocorrido_em < :ate");
            params.put("ate", Timestamp.from(filtro.ate()));
        }
        return condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
    }
}

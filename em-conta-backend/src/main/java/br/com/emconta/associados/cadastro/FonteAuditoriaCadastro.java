package br.com.emconta.associados.cadastro;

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
 * Histórico de cadastro dos associados como fonte da auditoria unificada. Só o resumo sai daqui (ação, categoria
 * como área, associado como referência e a referência da UC, contato ou documento); os valores alterados ficam no
 * histórico do associado, que tem permissão própria.
 */
@Component
class FonteAuditoriaCadastro implements FonteAuditoria {

    private final JdbcClient jdbc;

    FonteAuditoriaCadastro(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Tipo tipo() {
        return Tipo.CADASTRO;
    }

    @Override
    @Transactional(readOnly = true)
    public long contar(Filtro filtro) {
        Map<String, Object> params = new HashMap<>();
        return jdbc.sql("select count(*) from historico_cadastro h" + where(filtro, params))
                .params(params)
                .query(Long.class)
                .single();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Registro> recentes(Filtro filtro, int limite) {
        Map<String, Object> params = new HashMap<>();
        return jdbc.sql("select h.id, h.ocorrido_em, h.autor_usuario_id, h.acao, h.categoria, h.referencia,"
                        + " h.associado_id, a.nome from historico_cadastro h join associado a on a.id = h.associado_id"
                        + where(filtro, params) + " order by h.ocorrido_em desc, h.id desc limit :limite")
                .params(params)
                .param("limite", limite)
                .query((rs, linha) -> new Registro(
                        Tipo.CADASTRO,
                        rs.getLong("id"),
                        rs.getTimestamp("ocorrido_em").toInstant(),
                        rs.getLong("autor_usuario_id"),
                        rs.getString("categoria"),
                        rs.getString("acao"),
                        "ASSOCIADO:" + rs.getLong("associado_id"),
                        rs.getString("nome"),
                        null,
                        null,
                        null,
                        null,
                        rs.getString("referencia")))
                .list();
    }

    private static String where(Filtro filtro, Map<String, Object> params) {
        List<String> condicoes = new ArrayList<>();
        if (filtro.area() != null) {
            condicoes.add("h.categoria = :area");
            params.put("area", filtro.area());
        }
        if (filtro.autorId() != null) {
            condicoes.add("h.autor_usuario_id = :autor");
            params.put("autor", filtro.autorId());
        }
        if (filtro.desde() != null) {
            condicoes.add("h.ocorrido_em >= :desde");
            params.put("desde", Timestamp.from(filtro.desde()));
        }
        if (filtro.ate() != null) {
            condicoes.add("h.ocorrido_em < :ate");
            params.put("ate", Timestamp.from(filtro.ate()));
        }
        return condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
    }
}

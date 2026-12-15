package br.com.emconta.configuracoes.nucleo;

import br.com.emconta.configuracoes.ParametroSistema;
import br.com.emconta.plataforma.auditoria.FonteAuditoria;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Auditoria das configurações (US-POR-04): somente inclusão; a leitura é paginada, da mais recente à mais antiga.
 * Autor nulo é o sistema (valor inicial da especificação).
 */
@Component
public class AuditoriaConfiguracao implements FonteAuditoria {

    public enum Area {
        EMPRESA,
        PARAMETROS,
        FERIADOS,
        /** Configuração do simulador de economia; a referência é a versão criada (VERSAO_n). */
        SIMULADOR
    }

    public enum Acao {
        VALOR_INICIAL,
        ALTERACAO,
        INCLUSAO,
        EXCLUSAO
    }

    public record Registro(
            long id,
            Instant ocorridoEm,
            Long autorId,
            Area area,
            Acao acao,
            String referencia,
            String campo,
            String antes,
            String depois,
            String justificativa) {}

    public record Filtro(Area area, String referencia, Long autorId, Instant desde, Instant ate) {}

    private final JdbcClient jdbc;

    AuditoriaConfiguracao(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void registrar(
            Instant quando,
            long autor,
            Area area,
            String referencia,
            String campo,
            String antes,
            String depois,
            String justificativa) {
        registrar(quando, autor, area, Acao.ALTERACAO, referencia, campo, antes, depois, justificativa);
    }

    void registrar(
            Instant quando,
            long autor,
            Area area,
            Acao acao,
            String referencia,
            String campo,
            String antes,
            String depois,
            String justificativa) {
        jdbc.sql("insert into auditoria_configuracao (ocorrido_em, autor_id, area, acao, referencia, campo, antes,"
                        + " depois, justificativa) values (:quando, :autor, :area, :acao, :referencia, :campo,"
                        + " :antes, :depois, :justificativa)")
                .param("quando", Timestamp.from(quando))
                .param("autor", autor)
                .param("area", area.name())
                .param("acao", acao.name())
                .param("referencia", referencia)
                .param("campo", campo)
                .param("antes", antes)
                .param("depois", depois)
                .param("justificativa", justificativa)
                .update();
    }

    @Override
    public Tipo tipo() {
        return Tipo.CONFIGURACOES;
    }

    @Override
    @Transactional(readOnly = true)
    public long contar(FonteAuditoria.Filtro filtro) {
        if (!areaReconhecida(filtro)) {
            return 0;
        }
        return listar(comum(filtro), 0, 1).getTotalElements();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FonteAuditoria.Registro> recentes(FonteAuditoria.Filtro filtro, int limite) {
        if (!areaReconhecida(filtro)) {
            return List.of();
        }
        return listar(comum(filtro), 0, limite).getContent().stream()
                .map(r -> new FonteAuditoria.Registro(
                        Tipo.CONFIGURACOES,
                        r.id(),
                        r.ocorridoEm(),
                        r.autorId(),
                        r.area().name(),
                        r.acao().name(),
                        r.referencia(),
                        rotulo(r),
                        r.campo(),
                        r.antes(),
                        r.depois(),
                        r.justificativa(),
                        null))
                .toList();
    }

    private static boolean areaReconhecida(FonteAuditoria.Filtro f) {
        return f.area() == null
                || f.area().equals("EMPRESA")
                || f.area().equals("PARAMETROS")
                || f.area().equals("FERIADOS")
                || f.area().equals("SIMULADOR");
    }

    private static Filtro comum(FonteAuditoria.Filtro f) {
        return new Filtro(f.area() == null ? null : Area.valueOf(f.area()), null, f.autorId(), f.desde(), f.ate());
    }

    /** Título do parâmetro, quando a área é PARAMETROS. */
    public static String rotulo(Registro r) {
        if (r.area() != Area.PARAMETROS) {
            return null;
        }
        try {
            return ParametroSistema.valueOf(r.referencia()).titulo();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Transactional(readOnly = true)
    public Page<Registro> listar(Filtro filtro, int pagina, int tamanho) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        if (filtro.area() != null) {
            condicoes.add("area = :area");
            params.put("area", filtro.area().name());
        }
        if (filtro.referencia() != null) {
            condicoes.add("referencia = :referencia");
            params.put("referencia", filtro.referencia());
        }
        if (filtro.autorId() != null) {
            condicoes.add("autor_id = :autor");
            params.put("autor", filtro.autorId());
        }
        if (filtro.desde() != null) {
            condicoes.add("ocorrido_em >= :desde");
            params.put("desde", Timestamp.from(filtro.desde()));
        }
        if (filtro.ate() != null) {
            condicoes.add("ocorrido_em < :ate");
            params.put("ate", Timestamp.from(filtro.ate()));
        }
        String where = condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
        long total = jdbc.sql("select count(*) from auditoria_configuracao" + where)
                .params(params)
                .query(Long.class)
                .single();
        List<Registro> itens = jdbc.sql("select * from auditoria_configuracao" + where
                        + " order by ocorrido_em desc, id desc limit :limite offset :deslocamento")
                .params(params)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query((rs, linha) -> new Registro(
                        rs.getLong("id"),
                        rs.getTimestamp("ocorrido_em").toInstant(),
                        (Long) rs.getObject("autor_id", Long.class),
                        Area.valueOf(rs.getString("area")),
                        Acao.valueOf(rs.getString("acao")),
                        rs.getString("referencia"),
                        rs.getString("campo"),
                        rs.getString("antes"),
                        rs.getString("depois"),
                        rs.getString("justificativa")))
                .list();
        return new PageImpl<>(itens, PageRequest.of(pagina, tamanho), total);
    }
}

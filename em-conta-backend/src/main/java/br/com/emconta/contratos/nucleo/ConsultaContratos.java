package br.com.emconta.contratos.nucleo;

import br.com.emconta.contratos.nucleo.Contratos.Situacao;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Leitura de contratos: lista com contagens, detalhe com signatários e trilha, e os candidatos do NC-01. */
@Service
public class ConsultaContratos {

    public record Resumo(
            long id,
            String numero,
            String tipo,
            String documento,
            long associadoId,
            String associadoNome,
            String associadoTipo,
            Situacao situacao,
            int assinaturas,
            int signatarios,
            Instant criadoEm,
            Instant concluidoEm,
            long versao) {}

    public record Signatario(
            long id,
            int ordem,
            String papel,
            String nome,
            String emailMascarado,
            String situacao,
            Instant enviadoEm,
            Instant assinadoEm,
            Instant recusadoEm,
            String motivoRecusa,
            int lembretes) {}

    public record Evento(String tipo, String detalhe, Long autorId, Instant ocorridoEm) {}

    public record Uc(long id, String numero, String denominacao) {}

    public record Detalhe(
            Resumo resumo,
            int modeloVersao,
            long modeloId,
            long criadoPor,
            Instant enviadoEm,
            Instant canceladoEm,
            Long canceladoPor,
            String motivoCancelamento,
            String observacaoCancelamento,
            List<Signatario> signatarios,
            List<Uc> ucs,
            List<Evento> eventos) {}

    public record Filtro(
            List<Situacao> situacoes, String busca, String tipo, Long associadoId, Instant desde, Instant ate) {}

    public record Contagens(long todos, long assinados, long aguardando, long recusados) {}

    public record Pagina(Page<Resumo> contratos, Contagens contagens) {}

    public record UcCandidata(long id, String numero, String denominacao, boolean contratada) {}

    public record Candidato(
            long id,
            String nome,
            String tipo,
            String documentoMascarado,
            boolean temAdesaoAssinada,
            List<UcCandidata> ucs) {}

    private static final String SELECT = "select c.*, a.nome associado_nome, a.tipo associado_tipo,"
            + " (select count(*) from contrato_signatario s where s.contrato_id = c.id and s.situacao = 'ASSINADO')"
            + " assinaturas, (select count(*) from contrato_signatario s where s.contrato_id = c.id) signatarios"
            + " from contrato c join associado a on a.id = c.associado_id";

    private final JdbcClient jdbc;

    ConsultaContratos(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Pagina listar(Filtro filtro, int pagina, int tamanho) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        if (filtro.situacoes() != null && !filtro.situacoes().isEmpty()) {
            condicoes.add("c.situacao in (:situacoes)");
            params.put("situacoes", filtro.situacoes().stream().map(Enum::name).toList());
        }
        if (filtro.tipo() != null) {
            condicoes.add("c.tipo = :tipo");
            params.put("tipo", filtro.tipo());
        }
        if (filtro.associadoId() != null) {
            condicoes.add("c.associado_id = :associado");
            params.put("associado", filtro.associadoId());
        }
        if (filtro.desde() != null) {
            condicoes.add("c.criado_em >= :desde");
            params.put("desde", Timestamp.from(filtro.desde()));
        }
        if (filtro.ate() != null) {
            condicoes.add("c.criado_em < :ate");
            params.put("ate", Timestamp.from(filtro.ate()));
        }
        String termo = filtro.busca() == null ? "" : filtro.busca().strip();
        if (!termo.isEmpty()) {
            condicoes.add("(a.nome like :trecho escape '!' or c.modelo_nome like :trecho escape '!')");
            params.put(
                    "trecho", "%" + termo.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        String where = condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
        long total = jdbc.sql("select count(*) from contrato c join associado a on a.id = c.associado_id" + where)
                .params(params)
                .query(Long.class)
                .single();
        List<Resumo> itens = jdbc.sql(SELECT + where + " order by c.criado_em desc, c.id desc limit :l offset :o")
                .params(params)
                .param("l", tamanho)
                .param("o", (long) pagina * tamanho)
                .query(ConsultaContratos::resumo)
                .list();
        Contagens contagens = jdbc.sql("select count(*), coalesce(sum(situacao = 'ASSINADO'), 0),"
                        + " coalesce(sum(situacao in ('AGUARDANDO', 'PARCIAL')), 0),"
                        + " coalesce(sum(situacao = 'RECUSADO'), 0) from contrato")
                .query((rs, n) -> new Contagens(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)))
                .single();
        return new Pagina(new PageImpl<>(itens, PageRequest.of(pagina, tamanho), total), contagens);
    }

    @Transactional(readOnly = true)
    public Detalhe detalhe(long id) {
        Map<String, Object> extra = new LinkedHashMap<>();
        Resumo resumo = jdbc.sql(SELECT + " where c.id = :id")
                .param("id", id)
                .query((rs, n) -> {
                    extra.put("modelo_versao", rs.getInt("modelo_versao"));
                    extra.put("modelo_id", rs.getLong("modelo_id"));
                    extra.put("criado_por", rs.getLong("criado_por"));
                    extra.put("enviado_em", instante(rs.getTimestamp("enviado_em")));
                    extra.put("cancelado_em", instante(rs.getTimestamp("cancelado_em")));
                    extra.put("cancelado_por", rs.getObject("cancelado_por", Long.class));
                    extra.put("motivo", rs.getString("motivo_cancelamento"));
                    extra.put("observacao", rs.getString("observacao_cancelamento"));
                    return resumo(rs, n);
                })
                .optional()
                .orElseThrow(Contratos::naoEncontrado);
        List<Signatario> signatarios = jdbc.sql(
                        "select * from contrato_signatario where contrato_id = :id order by ordem")
                .param("id", id)
                .query((rs, n) -> new Signatario(
                        rs.getLong("id"),
                        rs.getInt("ordem"),
                        rs.getString("papel"),
                        rs.getString("nome"),
                        mascarar(rs.getString("email")),
                        rs.getString("situacao"),
                        instante(rs.getTimestamp("enviado_em")),
                        instante(rs.getTimestamp("assinado_em")),
                        instante(rs.getTimestamp("recusado_em")),
                        rs.getString("motivo_recusa"),
                        rs.getInt("lembretes")))
                .list();
        List<Uc> ucs = jdbc.sql("select u.id, u.numero, u.denominacao from contrato_uc cu"
                        + " join unidade_consumidora u on u.id = cu.uc_id where cu.contrato_id = :id order by u.numero")
                .param("id", id)
                .query((rs, n) -> new Uc(rs.getLong(1), rs.getString(2), rs.getString(3)))
                .list();
        List<Evento> eventos = jdbc.sql("select tipo, detalhe, autor_usuario_id, ocorrido_em from contrato_evento"
                        + " where contrato_id = :id order by ocorrido_em, id")
                .param("id", id)
                .query((rs, n) -> new Evento(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getObject(3, Long.class),
                        rs.getTimestamp(4).toInstant()))
                .list();
        return new Detalhe(
                resumo,
                (Integer) extra.get("modelo_versao"),
                (Long) extra.get("modelo_id"),
                (Long) extra.get("criado_por"),
                (Instant) extra.get("enviado_em"),
                (Instant) extra.get("cancelado_em"),
                (Long) extra.get("cancelado_por"),
                (String) extra.get("motivo"),
                (String) extra.get("observacao"),
                signatarios,
                ucs,
                eventos);
    }

    /** Associados para o novo contrato (NC-01): nome ou início do documento, com as UCs e o que já está contratado. */
    @Transactional(readOnly = true)
    public List<Candidato> candidatos(String busca) {
        String termo = busca == null ? "" : busca.strip();
        if (termo.length() < 2) {
            return List.of();
        }
        String trecho = "%" + termo.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        String digitos = termo.replaceAll("\\D", "");
        List<Map<String, Object>> linhas = jdbc.sql("select a.id, a.nome, a.tipo, a.documento,"
                        + " exists (select 1 from contrato c where c.associado_id = a.id and c.tipo = 'ADESAO'"
                        + " and c.situacao = 'ASSINADO') adesao from associado a where a.nome like :trecho escape '!'"
                        + (digitos.length() >= 3 ? " or a.documento like :doc" : "") + " order by a.nome limit 10")
                .param("trecho", trecho)
                .param("doc", digitos + "%")
                .query()
                .listOfRows();
        List<Candidato> candidatos = new ArrayList<>();
        for (Map<String, Object> l : linhas) {
            long id = ((Number) l.get("id")).longValue();
            List<UcCandidata> ucs = jdbc.sql(
                            "select u.id, u.numero, u.denominacao, exists (select 1 from contrato_uc cu"
                                    + " join contrato c on c.id = cu.contrato_id where cu.uc_id = u.id and c.situacao = 'ASSINADO')"
                                    + " contratada from unidade_consumidora u where u.associado_id = :id order by u.numero")
                    .param("id", id)
                    .query((rs, n) ->
                            new UcCandidata(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBoolean(4)))
                    .list();
            String tipo = (String) l.get("tipo");
            String doc = (String) l.get("documento");
            candidatos.add(new Candidato(
                    id,
                    (String) l.get("nome"),
                    tipo,
                    "PF".equals(tipo)
                            ? doc.substring(0, 3) + ".***.***-" + doc.substring(9)
                            : doc.substring(0, 2) + "." + doc.substring(2, 5) + ".***/" + doc.substring(8, 12) + "-"
                                    + doc.substring(12),
                    ((Number) l.get("adesao")).intValue() == 1,
                    ucs));
        }
        return candidatos;
    }

    private static Resumo resumo(ResultSet rs, int n) throws SQLException {
        Instant criado = rs.getTimestamp("criado_em").toInstant();
        long id = rs.getLong("id");
        return new Resumo(
                id,
                Contratos.numero(id, criado),
                rs.getString("tipo"),
                rs.getString("modelo_nome"),
                rs.getLong("associado_id"),
                rs.getString("associado_nome"),
                rs.getString("associado_tipo"),
                Situacao.valueOf(rs.getString("situacao")),
                rs.getInt("assinaturas"),
                rs.getInt("signatarios"),
                criado,
                instante(rs.getTimestamp("concluido_em")),
                rs.getLong("versao"));
    }

    private static Instant instante(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    /** "joana.silva@x.com" → "jo***@x.com". */
    static String mascarar(String email) {
        int arroba = email.indexOf('@');
        if (arroba < 1) {
            return "***";
        }
        return email.substring(0, Math.min(2, arroba)) + "***" + email.substring(arroba);
    }
}

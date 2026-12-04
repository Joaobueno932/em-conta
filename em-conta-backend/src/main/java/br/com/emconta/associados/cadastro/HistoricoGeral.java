package br.com.emconta.associados.cadastro;

import br.com.emconta.associados.cadastro.AcaoHistorico.CategoriaHistorico;
import br.com.emconta.associados.cadastro.HistoricoCadastro.Alteracao;
import br.com.emconta.associados.cadastro.HistoricoCadastro.Registro;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Histórico de alterações entre associados (tela "Histórico de alterações", HA-01 a HA-08, e os detalhes
 * DT-01 a DT-11): os mesmos registros do histórico de cada associado, com busca pelo associado (nome, razão
 * social, nome fantasia ou início do CPF/CNPJ), filtros de categoria, associado, autor e período (instantes
 * UTC; o dia local é convertido pela tela) e ordem. Somente leitura.
 */
@Component
public class HistoricoGeral {

    public static final int TAMANHO_MAXIMO_PAGINA = 100;
    private static final int MINIMO_PARA_BUSCAR_DOCUMENTO = 3;
    private static final Pattern DOCUMENTO_PARCIAL = Pattern.compile("[0-9A-Z]+");

    private final JdbcClient jdbc;
    private final JsonMapper json;

    HistoricoGeral(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public enum Ordem {
        RECENTES("h.ocorrido_em desc, h.id desc"),
        ANTIGOS("h.ocorrido_em asc, h.id asc");

        private final String sql;

        Ordem(String sql) {
            this.sql = sql;
        }
    }

    /** {@code acoes} vazio ou nulo: todas as ações. */
    public record Filtro(
            String busca,
            CategoriaHistorico categoria,
            List<AcaoHistorico> acoes,
            Long associadoId,
            Long autorId,
            Instant desde,
            Instant ate,
            Ordem ordem,
            int pagina,
            int tamanho) {}

    /** Registro com o associado a que se refere. */
    public record Item(Registro registro, long associadoId, String associadoNome, TipoPessoa associadoTipo) {}

    private static final String SELECAO = "select h.id, h.associado_id, h.uc_id, h.contato_id, h.ocorrido_em,"
            + " h.autor_usuario_id, h.acao, h.referencia, h.alteracoes, a.nome as associado_nome,"
            + " a.tipo as associado_tipo from historico_cadastro h join associado a on a.id = h.associado_id";

    @Transactional(readOnly = true)
    public Page<Item> consultar(Filtro filtro) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> parametros = new LinkedHashMap<>();
        if (filtro.categoria() != null) {
            where.append(" and h.categoria = :categoria");
            parametros.put("categoria", filtro.categoria().name());
        }
        if (filtro.acoes() != null && !filtro.acoes().isEmpty()) {
            where.append(" and h.acao in (:acoes)");
            parametros.put("acoes", filtro.acoes().stream().map(Enum::name).toList());
        }
        if (filtro.associadoId() != null) {
            where.append(" and h.associado_id = :associado");
            parametros.put("associado", filtro.associadoId());
        }
        if (filtro.autorId() != null) {
            where.append(" and h.autor_usuario_id = :autor");
            parametros.put("autor", filtro.autorId());
        }
        if (filtro.desde() != null) {
            where.append(" and h.ocorrido_em >= :desde");
            parametros.put("desde", Timestamp.from(filtro.desde()));
        }
        if (filtro.ate() != null) {
            where.append(" and h.ocorrido_em < :ate");
            parametros.put("ate", Timestamp.from(filtro.ate()));
        }
        String termo = Textos.limpar(filtro.busca());
        if (termo != null) {
            String documento = Documentos.normalizar(termo);
            boolean buscaDocumento = documento.length() >= MINIMO_PARA_BUSCAR_DOCUMENTO
                    && DOCUMENTO_PARCIAL.matcher(documento).matches();
            where.append(" and (a.nome like :trecho escape '!' or a.nome_fantasia like :trecho escape '!'");
            parametros.put("trecho", "%" + escaparLike(termo) + "%");
            if (buscaDocumento) {
                where.append(" or a.documento like :documento");
                parametros.put("documento", documento + "%");
            }
            where.append(")");
        }
        var contagem =
                jdbc.sql("select count(*) from historico_cadastro h join associado a on a.id = h.associado_id" + where);
        var consulta =
                jdbc.sql(SELECAO + where + " order by " + filtro.ordem().sql + " limit :limite offset :deslocamento");
        for (Map.Entry<String, Object> p : parametros.entrySet()) {
            contagem = contagem.param(p.getKey(), p.getValue());
            consulta = consulta.param(p.getKey(), p.getValue());
        }
        long total = contagem.query(Long.class).single();
        List<Item> itens = consulta.param("limite", filtro.tamanho())
                .param("deslocamento", (long) filtro.pagina() * filtro.tamanho())
                .query(this::item)
                .list();
        return new PageImpl<>(itens, PageRequest.of(filtro.pagina(), filtro.tamanho()), total);
    }

    @Transactional(readOnly = true)
    public Optional<Item> obter(long id) {
        return jdbc.sql(SELECAO + " where h.id = :id")
                .param("id", id)
                .query(this::item)
                .optional();
    }

    private Item item(ResultSet rs, int linha) throws SQLException {
        Registro registro = new Registro(
                rs.getLong("id"),
                rs.getTimestamp("ocorrido_em").toInstant(),
                AcaoHistorico.valueOf(rs.getString("acao")),
                rs.getObject("uc_id", Long.class),
                rs.getObject("contato_id", Long.class),
                rs.getString("referencia"),
                rs.getLong("autor_usuario_id"),
                Arrays.asList(json.readValue(rs.getString("alteracoes"), Alteracao[].class)));
        return new Item(
                registro,
                rs.getLong("associado_id"),
                rs.getString("associado_nome"),
                TipoPessoa.valueOf(rs.getString("associado_tipo")));
    }

    private static String escaparLike(String valor) {
        return valor.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}

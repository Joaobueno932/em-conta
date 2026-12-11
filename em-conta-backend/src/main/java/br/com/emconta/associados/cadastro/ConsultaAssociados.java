package br.com.emconta.associados.cadastro;

import br.com.emconta.associados.MotivoDescadastrar;
import br.com.emconta.associados.SituacaoAssociado;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Listagem paginada de associados: uma consulta para a página (com a contagem de UCs em subconsulta,
 * sem N+1) e outra para o total. Busca por nome, razão social ou nome fantasia (trecho, sem
 * diferenciar acentos e caixa pela collation da coluna) e por CPF/CNPJ (início do documento
 * normalizado).
 */
@Component
public class ConsultaAssociados {

    public static final int TAMANHO_MAXIMO_PAGINA = 100;
    private static final int MINIMO_PARA_BUSCAR_DOCUMENTO = 3;
    private static final Pattern DOCUMENTO_PARCIAL = Pattern.compile("[0-9A-Z]+");

    private final JdbcClient jdbc;

    ConsultaAssociados(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public enum Ordenacao {
        NOME("a.nome asc, a.id asc"),
        CADASTRO_RECENTE("a.criado_em desc, a.id desc");

        private final String sql;

        Ordenacao(String sql) {
            this.sql = sql;
        }
    }

    /**
     * {@code responsavelId}: só associados em que o usuário é responsável. Recortes opcionais: situação, investidor
     * (instituição), tag (ex.: "Compensação de créditos"), negativados e importados do GDASH.
     */
    public record Filtro(
            String busca,
            TipoPessoa tipo,
            Long responsavelId,
            Ordenacao ordenacao,
            int pagina,
            int tamanho,
            SituacaoAssociado situacao,
            Long instituicaoId,
            Long tagId,
            Boolean negativado,
            Boolean gdash,
            MotivoDescadastrar descadastrar) {

        public Filtro(String busca, TipoPessoa tipo, Long responsavelId, Ordenacao ordenacao, int pagina, int tamanho) {
            this(busca, tipo, responsavelId, ordenacao, pagina, tamanho, null, null, null, null, null, null);
        }
    }

    public record Resumo(
            long id,
            TipoPessoa tipo,
            String documento,
            String nome,
            String nomeFantasia,
            long quantidadeUcs,
            Instant criadoEm,
            SituacaoAssociado situacao,
            Long instituicaoId,
            String instituicaoNome,
            boolean negativado,
            boolean descadastrar,
            MotivoDescadastrar motivoDescadastrar,
            boolean gdash) {}

    @Transactional(readOnly = true)
    public Page<Resumo> listar(Filtro filtro) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        java.util.Map<String, Object> recortes = new java.util.HashMap<>();
        if (filtro.situacao() != null) {
            where.append(" and a.situacao = :situacao");
            recortes.put("situacao", filtro.situacao().name());
        }
        if (filtro.instituicaoId() != null) {
            where.append(" and a.instituicao_id = :instituicao");
            recortes.put("instituicao", filtro.instituicaoId());
        }
        if (filtro.tagId() != null) {
            where.append(" and exists (select 1 from associado_tag t where t.associado_id = a.id and t.tag_id = :tag)");
            recortes.put("tag", filtro.tagId());
        }
        if (filtro.negativado() != null) {
            where.append(filtro.negativado() ? " and a.negativacao is not null" : " and a.negativacao is null");
        }
        if (filtro.gdash() != null) {
            where.append(filtro.gdash() ? " and a.gdash_id is not null" : " and a.gdash_id is null");
        }
        if (filtro.descadastrar() != null) {
            where.append(" and a.descadastrar_motivo = :motivoDescadastrar");
            recortes.put("motivoDescadastrar", filtro.descadastrar().name());
        }
        String termo = Textos.limpar(filtro.busca());
        String documento = termo == null ? "" : Documentos.normalizar(termo);
        boolean buscaDocumento = documento.length() >= MINIMO_PARA_BUSCAR_DOCUMENTO
                && DOCUMENTO_PARCIAL.matcher(documento).matches();
        if (filtro.tipo() != null) {
            where.append(" and a.tipo = :tipo");
        }
        if (filtro.responsavelId() != null) {
            where.append(" and exists (select 1 from associado_equipe e where e.associado_id = a.id"
                    + " and e.papel = 'RESPONSAVEL' and e.usuario_id = :responsavel)");
        }
        if (termo != null) {
            where.append(" and (a.nome like :trecho escape '!' or a.nome_fantasia like :trecho escape '!'");
            if (buscaDocumento) {
                where.append(" or a.documento like :documento");
            }
            where.append(")");
        }
        var contagem = jdbc.sql("select count(*) from associado a" + where).params(recortes);
        var pagina = jdbc.sql("select a.id, a.tipo, a.documento, a.nome, a.nome_fantasia, a.criado_em,"
                        + " a.situacao, a.instituicao_id, i.nome instituicao_nome, a.negativacao, a.descadastrar,"
                        + " a.descadastrar_motivo,"
                        + " a.gdash_id, (select count(*) from unidade_consumidora u where u.associado_id = a.id) as ucs"
                        + " from associado a left join instituicao i on i.id = a.instituicao_id" + where + " order by "
                        + filtro.ordenacao().sql + " limit :limite offset :deslocamento")
                .params(recortes);
        if (filtro.tipo() != null) {
            contagem = contagem.param("tipo", filtro.tipo().name());
            pagina = pagina.param("tipo", filtro.tipo().name());
        }
        if (filtro.responsavelId() != null) {
            contagem = contagem.param("responsavel", filtro.responsavelId());
            pagina = pagina.param("responsavel", filtro.responsavelId());
        }
        if (termo != null) {
            String trecho = "%" + escaparLike(termo) + "%";
            contagem = contagem.param("trecho", trecho);
            pagina = pagina.param("trecho", trecho);
            if (buscaDocumento) {
                contagem = contagem.param("documento", documento + "%");
                pagina = pagina.param("documento", documento + "%");
            }
        }
        long total = contagem.query(Long.class).single();
        List<Resumo> itens = pagina.param("limite", filtro.tamanho())
                .param("deslocamento", (long) filtro.pagina() * filtro.tamanho())
                .query((rs, linha) -> new Resumo(
                        rs.getLong("id"),
                        TipoPessoa.valueOf(rs.getString("tipo")),
                        rs.getString("documento"),
                        rs.getString("nome"),
                        rs.getString("nome_fantasia"),
                        rs.getLong("ucs"),
                        rs.getTimestamp("criado_em").toInstant(),
                        SituacaoAssociado.valueOf(rs.getString("situacao")),
                        rs.getObject("instituicao_id", Long.class),
                        rs.getString("instituicao_nome"),
                        rs.getString("negativacao") != null,
                        rs.getBoolean("descadastrar"),
                        rs.getString("descadastrar_motivo") == null
                                ? null
                                : MotivoDescadastrar.valueOf(rs.getString("descadastrar_motivo")),
                        rs.getString("gdash_id") != null))
                .list();
        return new PageImpl<>(itens, PageRequest.of(filtro.pagina(), filtro.tamanho()), total);
    }

    private static String escaparLike(String valor) {
        return valor.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}

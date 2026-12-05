package br.com.emconta.usinas.cadastro;

import br.com.emconta.associados.UnidadesConsumidoras;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Listagens paginadas de usinas, fazendas e vínculos. Uma consulta por página (contagens em
 * subconsulta, sem N+1) e outra para o total. Busca por nome (trecho, sem diferenciar acentos e caixa)
 * ou pelo código gerado ({@code USN-0001}, {@code FZD-0001}). As contagens vêm só das tabelas deste
 * módulo; nenhuma métrica energética é calculada. A busca de vínculos por UC, titular ou concessionária
 * passa pela API pública do módulo de associados.
 */
@Component
public class ConsultaUsinas {

    public static final int TAMANHO_MAXIMO_PAGINA = 100;
    private static final Pattern CODIGO_USINA = Pattern.compile("USN-?0*(\\d{1,18})");
    private static final Pattern CODIGO_FAZENDA = Pattern.compile("FZD-?0*(\\d{1,18})");
    private static final Pattern CODIGO_INSTITUICAO = Pattern.compile("INS-?0*(\\d{1,18})");

    /** Instituição efetiva da usina {@code u}, pela visão única (a da fazenda ou a própria). */
    private static final String JUNCAO_INSTITUICAO = " join usina_instituicao_efetiva e on e.usina_id = u.id"
            + " left join instituicao i on i.id = e.instituicao_id";

    private final JdbcClient jdbc;
    private final UnidadesConsumidoras ucs;

    ConsultaUsinas(JdbcClient jdbc, UnidadesConsumidoras ucs) {
        this.jdbc = jdbc;
        this.ucs = ucs;
    }

    public enum Ordenacao {
        NOME("u.nome asc, u.id asc"),
        CADASTRO_RECENTE("u.criado_em desc, u.id desc"),
        UCS_VINCULADAS("ucs desc, u.nome asc, u.id asc");

        private final String sql;

        Ordenacao(String sql) {
            this.sql = sql;
        }
    }

    public enum SituacaoVinculo {
        VIGENTES,
        ENCERRADOS,
        TODOS
    }

    /** Com ou sem UCs de vínculo vigente. */
    public enum UcsVinculadas {
        COM,
        SEM
    }

    /** {@code instituicaoId} filtra pela instituição efetiva (a da fazenda ou, sem fazenda, a própria). */
    public record FiltroUsinas(
            String busca,
            Long fazendaId,
            String uf,
            String cidade,
            Long responsavelId,
            Long instituicaoId,
            UcsVinculadas ucs,
            Ordenacao ordenacao,
            int pagina,
            int tamanho) {}

    /** Instituição como as listas mostram: inativa continua com o nome. */
    public record ReferenciaInstituicao(long id, String nome, boolean ativa) {}

    public record ResumoUsina(
            long id,
            String nome,
            Long fazendaId,
            String fazendaNome,
            String cidade,
            String uf,
            ReferenciaInstituicao instituicao,
            Long responsavelId,
            BigDecimal potenciaKwp,
            String marcaInversores,
            Integer quantidadeInversores,
            boolean recebeNovosClientes,
            long ucsVinculadas,
            long associadosDistintos,
            Instant criadoEm) {}

    /** UF e cidade de usinas cadastradas, para os filtros (OV-U01). */
    public record Localidade(String uf, String cidade) {}

    public record FiltroVinculos(
            SituacaoVinculo situacao,
            String busca,
            String concessionaria,
            LocalDate inicioDesde,
            int pagina,
            int tamanho) {}

    public record ResumoFazenda(
            long id, String nome, String cidade, String uf, ReferenciaInstituicao instituicao, long usinas) {}

    public record LinhaVinculo(
            long id,
            long ucId,
            long associadoId,
            LocalDate inicio,
            LocalDate fim,
            String motivoEncerramento,
            Instant criadoEm,
            long criadoPor,
            Instant encerradoEm,
            Long encerradoPor,
            long versao) {}

    @Transactional(readOnly = true)
    public Page<ResumoUsina> usinas(FiltroUsinas filtro) {
        List<String> condicoes = new ArrayList<>();
        List<Object[]> params = new ArrayList<>();
        String termo = Campos.limpar(filtro.busca());
        if (termo != null) {
            Matcher codigo = CODIGO_USINA.matcher(termo.toUpperCase(Locale.ROOT));
            if (codigo.matches()) {
                condicoes.add("u.id = :codigo");
                params.add(new Object[] {"codigo", Long.parseLong(codigo.group(1))});
            } else {
                condicoes.add("(u.nome like :trecho escape '!' or f.nome like :trecho escape '!')");
                params.add(new Object[] {"trecho", "%" + escaparLike(termo) + "%"});
            }
        }
        if (filtro.fazendaId() != null) {
            condicoes.add("u.fazenda_id = :fazenda");
            params.add(new Object[] {"fazenda", filtro.fazendaId()});
        }
        if (filtro.uf() != null) {
            condicoes.add("u.uf = :uf");
            params.add(new Object[] {"uf", Campos.uf(filtro.uf())});
        }
        String cidade = Campos.limpar(filtro.cidade());
        if (cidade != null) {
            // Sem diferenciar acentos e caixa (collation da coluna).
            condicoes.add("u.cidade = :cidade");
            params.add(new Object[] {"cidade", cidade});
        }
        if (filtro.responsavelId() != null) {
            condicoes.add("u.responsavel_id = :responsavel");
            params.add(new Object[] {"responsavel", filtro.responsavelId()});
        }
        if (filtro.instituicaoId() != null) {
            condicoes.add("e.instituicao_id = :instituicao");
            params.add(new Object[] {"instituicao", filtro.instituicaoId()});
        }
        if (filtro.ucs() != null) {
            condicoes.add((filtro.ucs() == UcsVinculadas.SEM ? "not " : "")
                    + "exists (select 1 from vinculo_uc_usina v where v.usina_id = u.id and v.fim is null)");
        }
        String where = condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
        String from = " from usina u left join fazenda f on f.id = u.fazenda_id" + JUNCAO_INSTITUICAO;

        var contagem = jdbc.sql("select count(*)" + from + where);
        var pagina = jdbc.sql("select u.id, u.nome, u.fazenda_id, f.nome as fazenda_nome, u.cidade, u.uf, u.criado_em,"
                + " i.id as instituicao_id, i.nome as instituicao_nome, i.ativa as instituicao_ativa,"
                + " u.responsavel_id, u.potencia_kwp, u.marca_inversores, u.quantidade_inversores,"
                + " u.recebe_novos_clientes,"
                + " (select count(*) from vinculo_uc_usina v where v.usina_id = u.id and v.fim is null) as ucs,"
                + " (select count(distinct v.associado_id) from vinculo_uc_usina v"
                + " where v.usina_id = u.id and v.fim is null) as associados"
                + from + where + " order by " + filtro.ordenacao().sql + " limit :limite offset :deslocamento");
        for (Object[] p : params) {
            contagem = contagem.param((String) p[0], p[1]);
            pagina = pagina.param((String) p[0], p[1]);
        }
        long total = contagem.query(Long.class).single();
        List<ResumoUsina> itens = pagina.param("limite", filtro.tamanho())
                .param("deslocamento", (long) filtro.pagina() * filtro.tamanho())
                .query((rs, linha) -> new ResumoUsina(
                        rs.getLong("id"),
                        rs.getString("nome"),
                        rs.getObject("fazenda_id", Long.class),
                        rs.getString("fazenda_nome"),
                        rs.getString("cidade"),
                        rs.getString("uf"),
                        instituicao(rs),
                        rs.getObject("responsavel_id", Long.class),
                        rs.getBigDecimal("potencia_kwp"),
                        rs.getString("marca_inversores"),
                        rs.getObject("quantidade_inversores", Integer.class),
                        rs.getBoolean("recebe_novos_clientes"),
                        rs.getLong("ucs"),
                        rs.getLong("associados"),
                        rs.getTimestamp("criado_em").toInstant()))
                .list();
        return new PageImpl<>(itens, PageRequest.of(filtro.pagina(), filtro.tamanho()), total);
    }

    /** UFs e cidades distintas das usinas cadastradas, em ordem de UF e cidade. */
    @Transactional(readOnly = true)
    public List<Localidade> localidades() {
        return jdbc.sql("select distinct uf, cidade from usina where uf is not null or cidade is not null"
                        + " order by uf, cidade")
                .query((rs, linha) -> new Localidade(rs.getString("uf"), rs.getString("cidade")))
                .list();
    }

    /**
     * Fazendas por nome ou código; {@code instituicaoId} filtra pela instituição e {@code semInstituicao} acha as
     * que ainda não têm (para o preenchimento).
     */
    @Transactional(readOnly = true)
    public Page<ResumoFazenda> fazendas(FiltroFazendas filtro) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        String termo = Campos.limpar(filtro.busca());
        if (termo != null) {
            Matcher codigo = CODIGO_FAZENDA.matcher(termo.toUpperCase(Locale.ROOT));
            if (codigo.matches()) {
                condicoes.add("f.id = :codigo");
                params.put("codigo", Long.parseLong(codigo.group(1)));
            } else {
                condicoes.add("f.nome like :trecho escape '!'");
                params.put("trecho", "%" + escaparLike(termo) + "%");
            }
        }
        if (filtro.semInstituicao()) {
            condicoes.add("f.instituicao_id is null");
        } else if (filtro.instituicaoId() != null) {
            condicoes.add("f.instituicao_id = :instituicao");
            params.put("instituicao", filtro.instituicaoId());
        }
        String where = condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
        var contagem = jdbc.sql("select count(*) from fazenda f" + where).params(params);
        var consulta = jdbc.sql("select f.id, f.nome, f.cidade, f.uf, i.id as instituicao_id,"
                        + " i.nome as instituicao_nome, i.ativa as instituicao_ativa,"
                        + " (select count(*) from usina u where u.fazenda_id = f.id) as usinas"
                        + " from fazenda f left join instituicao i on i.id = f.instituicao_id" + where
                        + " order by f.nome, f.id limit :limite offset :deslocamento")
                .params(params);
        long total = contagem.query(Long.class).single();
        List<ResumoFazenda> itens = consulta.param("limite", filtro.tamanho())
                .param("deslocamento", (long) filtro.pagina() * filtro.tamanho())
                .query((rs, linha) -> new ResumoFazenda(
                        rs.getLong("id"),
                        rs.getString("nome"),
                        rs.getString("cidade"),
                        rs.getString("uf"),
                        instituicao(rs),
                        rs.getLong("usinas")))
                .list();
        return new PageImpl<>(itens, PageRequest.of(filtro.pagina(), filtro.tamanho()), total);
    }

    public record FiltroFazendas(String busca, Long instituicaoId, boolean semInstituicao, int pagina, int tamanho) {}

    public enum SituacaoInstituicao {
        ATIVAS,
        INATIVAS,
        TODAS
    }

    public record ResumoInstituicao(long id, String nome, boolean ativa, long fazendas, long usinas) {}

    /**
     * Instituições por nome ou código ({@code INS-0001}), com o número de fazendas e de usinas (instituição
     * efetiva: as das fazendas e as sem fazenda).
     */
    @Transactional(readOnly = true)
    public Page<ResumoInstituicao> instituicoes(String busca, SituacaoInstituicao situacao, int pagina, int tamanho) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        String termo = Campos.limpar(busca);
        if (termo != null) {
            Matcher codigo = CODIGO_INSTITUICAO.matcher(termo.toUpperCase(Locale.ROOT));
            if (codigo.matches()) {
                condicoes.add("i.id = :codigo");
                params.put("codigo", Long.parseLong(codigo.group(1)));
            } else {
                condicoes.add("i.nome like :trecho escape '!'");
                params.put("trecho", "%" + escaparLike(termo) + "%");
            }
        }
        if (situacao != SituacaoInstituicao.TODAS) {
            condicoes.add(situacao == SituacaoInstituicao.ATIVAS ? "i.ativa" : "not i.ativa");
        }
        String where = condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
        long total = jdbc.sql("select count(*) from instituicao i" + where)
                .params(params)
                .query(Long.class)
                .single();
        List<ResumoInstituicao> itens = jdbc.sql("select i.id, i.nome, i.ativa,"
                        + " (select count(*) from fazenda f where f.instituicao_id = i.id) as fazendas,"
                        + " (select count(*) from usina_instituicao_efetiva e where e.instituicao_id = i.id) as usinas"
                        + " from instituicao i" + where
                        + " order by i.nome, i.id limit :limite offset :deslocamento")
                .params(params)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query((rs, linha) -> new ResumoInstituicao(
                        rs.getLong("id"),
                        rs.getString("nome"),
                        rs.getBoolean("ativa"),
                        rs.getLong("fazendas"),
                        rs.getLong("usinas")))
                .list();
        return new PageImpl<>(itens, PageRequest.of(pagina, tamanho), total);
    }

    public record OpcaoInstituicao(long id, String nome, boolean ativa) {}

    /**
     * Instituições para escolher (só ativas) ou filtrar (com as inativas, que ainda podem ter fazendas e usinas),
     * por nome. Sem paginação: a lista é pequena e serve a um seletor.
     */
    @Transactional(readOnly = true)
    public List<OpcaoInstituicao> opcoesInstituicoes(boolean incluirInativas) {
        return jdbc.sql("select id, nome, ativa from instituicao" + (incluirInativas ? "" : " where ativa")
                        + " order by nome, id")
                .query((rs, linha) ->
                        new OpcaoInstituicao(rs.getLong("id"), rs.getString("nome"), rs.getBoolean("ativa")))
                .list();
    }

    /** Instituição efetiva de uma usina, pela visão única. */
    @Transactional(readOnly = true)
    public Optional<ReferenciaInstituicao> instituicaoEfetiva(long usinaId) {
        return jdbc.sql("select i.id as instituicao_id, i.nome as instituicao_nome, i.ativa as instituicao_ativa"
                        + " from usina_instituicao_efetiva e join instituicao i on i.id = e.instituicao_id"
                        + " where e.usina_id = :usina")
                .param("usina", usinaId)
                .query((rs, linha) -> instituicao(rs))
                .optional();
    }

    private static ReferenciaInstituicao instituicao(ResultSet rs) throws SQLException {
        Long id = rs.getObject("instituicao_id", Long.class);
        return id == null
                ? null
                : new ReferenciaInstituicao(id, rs.getString("instituicao_nome"), rs.getBoolean("instituicao_ativa"));
    }

    /**
     * Vínculos da usina, vigentes primeiro e depois os mais recentes. Busca (número da UC, titular ou CPF/CNPJ) e
     * concessionária são resolvidas pela API de associados sobre as UCs dos vínculos da usina.
     */
    @Transactional(readOnly = true)
    public Page<LinhaVinculo> vinculos(long usinaId, FiltroVinculos filtro) {
        StringBuilder condicoes = new StringBuilder(" where usina_id = :usina");
        condicoes.append(
                switch (filtro.situacao()) {
                    case VIGENTES -> " and fim is null";
                    case ENCERRADOS -> " and fim is not null";
                    case TODOS -> "";
                });
        if (filtro.inicioDesde() != null) {
            condicoes.append(" and inicio >= :desde");
        }
        String termo = Campos.limpar(filtro.busca());
        String concessionaria = Campos.limpar(filtro.concessionaria());
        Set<Long> ucsFiltradas = null;
        if (termo != null || concessionaria != null) {
            var candidatas = jdbc.sql("select distinct uc_id from vinculo_uc_usina" + condicoes)
                    .param("usina", usinaId);
            if (filtro.inicioDesde() != null) {
                candidatas = candidatas.param("desde", filtro.inicioDesde());
            }
            ucsFiltradas = ucs.filtrar(candidatas.query(Long.class).list(), termo, concessionaria);
            if (ucsFiltradas.isEmpty()) {
                return new PageImpl<>(List.of(), PageRequest.of(filtro.pagina(), filtro.tamanho()), 0);
            }
            condicoes.append(" and uc_id in (:ucs)");
        }
        var contagem =
                jdbc.sql("select count(*) from vinculo_uc_usina" + condicoes).param("usina", usinaId);
        var consulta = jdbc.sql("select id, uc_id, associado_id, inicio, fim, motivo_encerramento, criado_em,"
                        + " criado_por, encerrado_em, encerrado_por, versao from vinculo_uc_usina" + condicoes
                        + " order by fim is not null, inicio desc, id desc limit :limite offset :deslocamento")
                .param("usina", usinaId);
        if (filtro.inicioDesde() != null) {
            contagem = contagem.param("desde", filtro.inicioDesde());
            consulta = consulta.param("desde", filtro.inicioDesde());
        }
        if (ucsFiltradas != null) {
            contagem = contagem.param("ucs", ucsFiltradas);
            consulta = consulta.param("ucs", ucsFiltradas);
        }
        long total = contagem.query(Long.class).single();
        List<LinhaVinculo> itens = consulta.param("limite", filtro.tamanho())
                .param("deslocamento", (long) filtro.pagina() * filtro.tamanho())
                .query((rs, linha) -> new LinhaVinculo(
                        rs.getLong("id"),
                        rs.getLong("uc_id"),
                        rs.getLong("associado_id"),
                        rs.getObject("inicio", LocalDate.class),
                        rs.getObject("fim", LocalDate.class),
                        rs.getString("motivo_encerramento"),
                        rs.getTimestamp("criado_em").toInstant(),
                        rs.getLong("criado_por"),
                        rs.getTimestamp("encerrado_em") == null
                                ? null
                                : rs.getTimestamp("encerrado_em").toInstant(),
                        rs.getObject("encerrado_por", Long.class),
                        rs.getLong("versao")))
                .list();
        return new PageImpl<>(itens, PageRequest.of(filtro.pagina(), filtro.tamanho()), total);
    }

    public record Contagens(long ucsVinculadas, long associadosDistintos, long vinculosEncerrados) {}

    /** Indicadores da visão geral, calculados só dos vínculos cadastrais registrados. */
    @Transactional(readOnly = true)
    public Contagens contagens(long usinaId) {
        return jdbc.sql(
                        "select coalesce(sum(fim is null), 0) as ucs,"
                                + " count(distinct case when fim is null then associado_id end) as associados,"
                                + " coalesce(sum(fim is not null), 0) as encerrados from vinculo_uc_usina where usina_id = :usina")
                .param("usina", usinaId)
                .query((rs, linha) ->
                        new Contagens(rs.getLong("ucs"), rs.getLong("associados"), rs.getLong("encerrados")))
                .single();
    }

    public record ReferenciaUsina(long id, String nome) {}

    /** Nome das usinas por id, para listas de vínculos. */
    @Transactional(readOnly = true)
    public Map<Long, ReferenciaUsina> referencias(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, ReferenciaUsina> mapa = new HashMap<>();
        jdbc.sql("select id, nome from usina where id in (:ids)")
                .param("ids", ids)
                .query((rs, linha) -> new ReferenciaUsina(rs.getLong("id"), rs.getString("nome")))
                .list()
                .forEach(r -> mapa.put(r.id(), r));
        return mapa;
    }

    private static String escaparLike(String valor) {
        return valor.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}

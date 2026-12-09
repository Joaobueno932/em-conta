package br.com.emconta.comercial.nucleo;

import br.com.emconta.comercial.nucleo.IndicadoresComerciais.Indicador;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Metas comerciais (M13): de um indicador do catálogo, da equipe ou de uma pessoa, num mês. A apuração é calculada
 * na hora a partir das fontes; no mês fechado, vale a apuração congelada no fechamento e as metas não mudam mais.
 */
@Service
public class MetasComerciais {

    public enum Alvo {
        EQUIPE,
        USUARIO
    }

    public record Meta(
            long id,
            Alvo alvo,
            Long usuarioId,
            Indicador indicador,
            YearMonth competencia,
            BigDecimal valorAlvo,
            Instant atualizadaEm,
            long atualizadaPor,
            long versao) {}

    /** Meta com o realizado: ao vivo, ou congelado no fechamento do mês. */
    public record Apurada(
            long metaId,
            String alvo,
            Long usuarioId,
            String indicador,
            String unidade,
            BigDecimal valorAlvo,
            BigDecimal realizado,
            BigDecimal percentualAtingido,
            String formula,
            String fonte,
            Instant calculadoEm) {}

    public record Apuracao(YearMonth competencia, boolean fechada, Instant fechadaEm, List<Apurada> metas) {}

    private final JdbcClient jdbc;
    private final IndicadoresComerciais indicadores;
    private final JsonMapper json;
    private final Clock clock;

    MetasComerciais(JdbcClient jdbc, IndicadoresComerciais indicadores, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.indicadores = indicadores;
        this.json = json;
        this.clock = clock;
    }

    public List<Meta> listar(YearMonth competencia) {
        return jdbc.sql(SELECT + " where competencia = :c order by alvo, usuario_id, indicador")
                .param("c", competencia.toString())
                .query((rs, n) -> meta(rs))
                .list();
    }

    @Transactional
    public Meta criar(
            long autor, Alvo alvo, Long usuarioId, Indicador indicador, YearMonth competencia, BigDecimal valor) {
        validar(alvo, usuarioId, indicador, competencia, valor);
        exigirAberto(competencia);
        Instant agora = clock.instant();
        try {
            jdbc.sql("insert into meta_comercial (alvo, usuario_id, indicador, competencia, valor_alvo, criada_em,"
                            + " criada_por, atualizada_em, atualizada_por) values (:alvo, :u, :i, :c, :v, :agora, :autor,"
                            + " :agora, :autor)")
                    .param("alvo", alvo.name())
                    .param("u", alvo == Alvo.EQUIPE ? null : usuarioId)
                    .param("i", indicador.name())
                    .param("c", competencia.toString())
                    .param("v", valor)
                    .param("agora", Timestamp.from(agora))
                    .param("autor", autor)
                    .update();
        } catch (DuplicateKeyException e) {
            throw FalhaGestao.conflito(
                    "META_JA_CADASTRADA", "Já existe meta deste indicador para este alvo e mês. Edite a existente.");
        }
        return jdbc.sql(SELECT + " where alvo = :alvo and coalesce(usuario_id, 0) = :u and indicador = :i"
                        + " and competencia = :c")
                .param("alvo", alvo.name())
                .param("u", alvo == Alvo.EQUIPE ? 0L : usuarioId)
                .param("i", indicador.name())
                .param("c", competencia.toString())
                .query((rs, n) -> meta(rs))
                .single();
    }

    @Transactional
    public Meta editar(long autor, long id, long versao, BigDecimal valor) {
        Meta m = obter(id);
        exigirAberto(m.competencia());
        if (valor == null || valor.signum() <= 0) {
            throw FalhaGestao.campo("valorAlvo", "Informe um valor-alvo maior que zero.");
        }
        int alterados = jdbc.sql("update meta_comercial set valor_alvo = :v, atualizada_em = :agora,"
                        + " atualizada_por = :autor, versao = versao + 1 where id = :id and versao = :versao")
                .param("v", valor)
                .param("agora", Timestamp.from(clock.instant()))
                .param("autor", autor)
                .param("id", id)
                .param("versao", versao)
                .update();
        if (alterados == 0) {
            throw FalhaGestao.concorrente();
        }
        return obter(id);
    }

    @Transactional
    public void excluir(long id, long versao) {
        Meta m = obter(id);
        exigirAberto(m.competencia());
        if (jdbc.sql("delete from meta_comercial where id = :id and versao = :versao")
                        .param("id", id)
                        .param("versao", versao)
                        .update()
                == 0) {
            throw FalhaGestao.concorrente();
        }
    }

    public Meta obter(long id) {
        return jdbc.sql(SELECT + " where id = :id")
                .param("id", id)
                .query((rs, n) -> meta(rs))
                .optional()
                .orElseThrow(() -> FalhaGestao.naoEncontrado("META_NAO_ENCONTRADA", "Meta não encontrada."));
    }

    /** Apuração do mês: congelada se fechado, ao vivo se aberto. */
    @Transactional(readOnly = true)
    public Apuracao apuracao(YearMonth competencia) {
        Optional<Map<String, Object>> fechamento = jdbc
                .sql("select fechado_em, apuracao from fechamento_comercial where competencia = :c")
                .param("c", competencia.toString())
                .query()
                .listOfRows()
                .stream()
                .findFirst();
        if (fechamento.isPresent()) {
            List<Apurada> congeladas = json.readValue(
                    String.valueOf(fechamento.get().get("apuracao")), new TypeReference<List<Apurada>>() {});
            return new Apuracao(competencia, true, instante(fechamento.get().get("fechado_em")), congeladas);
        }
        return new Apuracao(competencia, false, null, apurarAoVivo(competencia));
    }

    List<Apurada> apurarAoVivo(YearMonth competencia) {
        List<Apurada> lista = new ArrayList<>();
        for (Meta m : listar(competencia)) {
            var r = indicadores.calcular(m.indicador(), competencia, m.usuarioId());
            BigDecimal pct = m.valorAlvo().signum() == 0
                    ? BigDecimal.ZERO
                    : r.valor().multiply(BigDecimal.valueOf(100)).divide(m.valorAlvo(), 1, RoundingMode.HALF_UP);
            lista.add(new Apurada(
                    m.id(),
                    m.alvo().name(),
                    m.usuarioId(),
                    m.indicador().name(),
                    m.indicador().unidade.name(),
                    m.valorAlvo(),
                    r.valor(),
                    pct,
                    m.indicador().formula,
                    m.indicador().fonte,
                    r.calculadoEm()));
        }
        return lista;
    }

    /** Fecha o mês: congela a apuração das metas (chamado pela aprovação das comissões). */
    void fechar(YearMonth competencia, long autor) {
        jdbc.sql("insert ignore into fechamento_comercial (competencia, fechado_em, fechado_por, apuracao)"
                        + " values (:c, :agora, :autor, :apuracao)")
                .param("c", competencia.toString())
                .param("agora", Timestamp.from(clock.instant()))
                .param("autor", autor)
                .param("apuracao", json.writeValueAsString(apurarAoVivo(competencia)))
                .update();
    }

    public boolean fechado(YearMonth competencia) {
        return jdbc.sql("select count(*) from fechamento_comercial where competencia = :c")
                        .param("c", competencia.toString())
                        .query(Long.class)
                        .single()
                > 0;
    }

    /** O próprio mês, se aberto; senão o primeiro mês aberto depois dele (ajustes nunca editam mês fechado). */
    YearMonth primeiroAberto(YearMonth desde) {
        YearMonth m = desde;
        while (fechado(m)) {
            m = m.plusMonths(1);
        }
        return m;
    }

    private void exigirAberto(YearMonth competencia) {
        if (fechado(competencia)) {
            throw FalhaGestao.conflito(
                    "MES_FECHADO", "O mês " + competencia + " está fechado: a apuração e as metas não mudam mais.");
        }
    }

    private static void validar(
            Alvo alvo, Long usuarioId, Indicador indicador, YearMonth competencia, BigDecimal valor) {
        if (alvo == null || indicador == null || competencia == null) {
            throw FalhaGestao.campo("indicador", "Informe alvo, indicador e mês.");
        }
        if (alvo == Alvo.USUARIO && usuarioId == null) {
            throw FalhaGestao.campo("usuarioId", "Informe a pessoa da meta individual.");
        }
        if (valor == null || valor.signum() <= 0) {
            throw FalhaGestao.campo("valorAlvo", "Informe um valor-alvo maior que zero.");
        }
        if (indicador.unidade == IndicadoresComerciais.Unidade.PERCENTUAL
                && valor.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw FalhaGestao.campo("valorAlvo", "Meta em percentual vai até 100.");
        }
    }

    private static final String SELECT =
            "select id, alvo, usuario_id, indicador, competencia, valor_alvo, atualizada_em,"
                    + " atualizada_por, versao from meta_comercial";

    private static Meta meta(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Meta(
                rs.getLong("id"),
                Alvo.valueOf(rs.getString("alvo")),
                rs.getObject("usuario_id", Long.class),
                Indicador.valueOf(rs.getString("indicador")),
                YearMonth.parse(rs.getString("competencia")),
                rs.getBigDecimal("valor_alvo"),
                rs.getTimestamp("atualizada_em").toInstant(),
                rs.getLong("atualizada_por"),
                rs.getLong("versao"));
    }

    static Instant instante(Object valor) {
        return switch (valor) {
            case null -> null;
            case Timestamp ts -> ts.toInstant();
            case java.time.LocalDateTime ldt -> ldt.toInstant(java.time.ZoneOffset.UTC);
            case Instant i -> i;
            default -> throw new IllegalStateException("Tipo de data inesperado: " + valor.getClass());
        };
    }
}

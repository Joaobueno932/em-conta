package br.com.emconta.comercial.nucleo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de indicadores comerciais (RN-BI-01/02), só com dados que já existem: contratos (M9), funil (M10),
 * cobranças (M12) e atendimento (M4). Cada indicador informa unidade, fórmula, fonte e quando foi calculado, e
 * tem o detalhe dos registros que compõem o total (RN-BI-05). O mês é recortado no fuso de negócio.
 *
 * <p>"Por pessoa": o vendedor atual do cadastro do associado (contratos, ativações e recebidos), o responsável da
 * oportunidade (funil) ou o responsável do atendimento.
 */
@Service
public class IndicadoresComerciais {

    public enum Unidade {
        QUANTIDADE,
        REAIS,
        PERCENTUAL
    }

    public enum Indicador {
        CONTRATOS_ASSINADOS(
                "Contratos assinados",
                Unidade.QUANTIDADE,
                "Contratos de adesão com todas as assinaturas concluídas no mês",
                "Contratos (M9); pessoa = vendedor atual do associado"),
        OPORTUNIDADES_CONVERTIDAS(
                "Oportunidades convertidas",
                Unidade.QUANTIDADE,
                "Oportunidades que viraram associado (contrato ligado assinado) no mês",
                "Funil (M10); pessoa = responsável da oportunidade"),
        TAXA_CONVERSAO(
                "Taxa de conversão",
                Unidade.PERCENTUAL,
                "Convertidas ÷ oportunidades encerradas no mês (associados, perdidas e não se encaixa) × 100",
                "Funil (M10); pessoa = responsável da oportunidade"),
        ASSOCIADOS_ATIVADOS(
                "Associados ativados",
                Unidade.QUANTIDADE,
                "Associados cuja primeira cobrança com valor maior que zero foi emitida no mês (provisório até o R2)",
                "Cobranças (M12); pessoa = vendedor atual do associado"),
        RECEBIDO_PRIMEIRA_COBRANCA(
                "Recebido na 1ª cobrança",
                Unidade.REAIS,
                "Soma do principal pago (sem juros, multa e acréscimos) da primeira cobrança paga de cada associado,"
                        + " pela data da baixa no mês",
                "Cobranças (M12); pessoa = vendedor atual do associado"),
        VALOR_RECEBIDO(
                "Valor recebido",
                Unidade.REAIS,
                "Soma do principal pago de todas as cobranças baixadas no mês (separado de emitido e vencido)",
                "Cobranças (M12); pessoa = vendedor atual do associado"),
        ATENDIMENTOS_ENCERRADOS(
                "Atendimentos encerrados",
                Unidade.QUANTIDADE,
                "Ciclos de atendimento encerrados no mês",
                "Atendimento (M4); pessoa = responsável do atendimento");

        public final String rotulo;
        public final Unidade unidade;
        public final String formula;
        public final String fonte;

        Indicador(String rotulo, Unidade unidade, String formula, String fonte) {
            this.rotulo = rotulo;
            this.unidade = unidade;
            this.formula = formula;
            this.fonte = fonte;
        }
    }

    /** Linha do detalhe: o registro que compõe o total. */
    public record Registro(String referencia, String descricao, Long pessoaId, BigDecimal valor, LocalDate data) {}

    public record Resultado(Indicador indicador, BigDecimal valor, Instant calculadoEm) {}

    /** Principal pago: valor pago menos juros, multa e acréscimos. */
    static final String PRINCIPAL = "(coalesce(c.valor_pago, 0) - coalesce(c.valor_juros_pago, 0)"
            + " - coalesce(c.valor_multa_pago, 0) - coalesce(c.valor_acrescimo_pago, 0))";

    /** Vendedor atual do associado (cadastro). */
    private static final String VENDEDOR = "(select e.usuario_id from associado_equipe e where e.associado_id = %s"
            + " and e.papel = 'VENDEDOR' limit 1)";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final ZoneId fuso = ZoneId.of("America/Campo_Grande");

    IndicadoresComerciais(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Total do indicador no mês, da equipe ({@code pessoa} nulo) ou de uma pessoa. */
    @Transactional(readOnly = true)
    public Resultado calcular(Indicador indicador, YearMonth mes, Long pessoa) {
        List<Registro> registros = detalhe(indicador, mes, pessoa);
        BigDecimal valor;
        if (indicador == Indicador.TAXA_CONVERSAO) {
            long encerradas = registros.size();
            long convertidas =
                    registros.stream().filter(r -> r.valor().signum() > 0).count();
            valor = encerradas == 0
                    ? BigDecimal.ZERO
                    : BigDecimal.valueOf(convertidas * 100L)
                            .divide(BigDecimal.valueOf(encerradas), 1, RoundingMode.HALF_UP);
        } else {
            valor = registros.stream().map(Registro::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        return new Resultado(indicador, valor, clock.instant());
    }

    /** Total por pessoa (ranking), sem os registros sem pessoa. */
    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> porPessoa(Indicador indicador, YearMonth mes) {
        Map<Long, BigDecimal> totais = new LinkedHashMap<>();
        detalhe(indicador, mes, null).stream()
                .filter(r -> r.pessoaId() != null)
                .forEach(r -> totais.merge(r.pessoaId(), r.valor(), BigDecimal::add));
        return totais;
    }

    /** Registros que compõem o total (para a quantidade, valor 1 por registro; na taxa, 1 = convertida). */
    @Transactional(readOnly = true)
    public List<Registro> detalhe(Indicador indicador, YearMonth mes, Long pessoa) {
        Timestamp inicio = Timestamp.from(mes.atDay(1).atStartOfDay(fuso).toInstant());
        Timestamp fim =
                Timestamp.from(mes.plusMonths(1).atDay(1).atStartOfDay(fuso).toInstant());
        String sql = switch (indicador) {
            case CONTRATOS_ASSINADOS ->
                "select concat('Contrato ', c.id) ref, a.nome descricao, " + VENDEDOR.formatted("c.associado_id")
                        + " pessoa, 1 valor, c.concluido_em data from contrato c join associado a on a.id ="
                        + " c.associado_id where c.tipo = 'ADESAO' and c.situacao = 'ASSINADO' and c.concluido_em"
                        + " >= :inicio and c.concluido_em < :fim";
            case OPORTUNIDADES_CONVERTIDAS ->
                "select concat('Oportunidade ', o.id) ref, o.nome descricao, o.responsavel_id pessoa, 1 valor,"
                        + " o.resultado_em data from oportunidade o where o.etapa = 'ASSOCIADO'"
                        + " and o.resultado_em >= :inicio and o.resultado_em < :fim";
            case TAXA_CONVERSAO ->
                "select concat('Oportunidade ', o.id) ref, concat(o.nome, ' — ', o.etapa) descricao,"
                        + " o.responsavel_id pessoa, if(o.etapa = 'ASSOCIADO', 1, 0) valor, o.resultado_em data"
                        + " from oportunidade o where o.etapa in ('ASSOCIADO', 'PERDIDO', 'NAO_ENCAIXA')"
                        + " and o.resultado_em >= :inicio and o.resultado_em < :fim";
            case ASSOCIADOS_ATIVADOS ->
                "select concat('Associado ', a.id) ref, a.nome descricao, " + VENDEDOR.formatted("a.id")
                        + " pessoa, 1 valor, p.primeira data from associado a join (select c.associado_id,"
                        + " min(c.criada_em) primeira from cobranca c where c.valor > 0 and c.situacao not in"
                        + " ('PROCESSANDO', 'FALHA') group by c.associado_id) p on p.associado_id = a.id"
                        + " where p.primeira >= :inicio and p.primeira < :fim";
            case RECEBIDO_PRIMEIRA_COBRANCA ->
                "select c.codigo ref, c.id cobranca_id, a.nome descricao, "
                        + VENDEDOR.formatted("c.associado_id") + " pessoa, " + PRINCIPAL + " valor, c.data_baixa data"
                        + " from cobranca c join associado a on a.id = c.associado_id where c.situacao = 'PAGA'"
                        + " and " + PRINCIPAL + " > 0 and c.data_baixa >= :diaInicio and c.data_baixa < :diaFim"
                        + " and not exists (select 1 from cobranca x where x.associado_id = c.associado_id"
                        + " and x.situacao = 'PAGA' and " + PRINCIPAL.replace("c.", "x.") + " > 0 and (x.data_baixa"
                        + " < c.data_baixa or (x.data_baixa = c.data_baixa and x.id < c.id)))";
            case VALOR_RECEBIDO ->
                "select c.codigo ref, c.id cobranca_id, a.nome descricao, "
                        + VENDEDOR.formatted("c.associado_id") + " pessoa, " + PRINCIPAL + " valor, c.data_baixa data"
                        + " from cobranca c join associado a on a.id = c.associado_id where c.situacao in ('PAGA',"
                        + " 'PARCIAL') and c.data_baixa >= :diaInicio and c.data_baixa < :diaFim";
            case ATENDIMENTOS_ENCERRADOS ->
                "select concat('ATD-', lpad(t.id, 6, '0')) ref, coalesce(ct.nome_perfil, 'Contato') descricao,"
                        + " t.responsavel_id pessoa, 1 valor, t.encerrado_em data from atd_atendimento t join"
                        + " atd_conversa v on v.id = t.conversa_id join atd_contato ct on ct.id = v.contato_id"
                        + " where t.situacao = 'ENCERRADO' and t.encerrado_em >= :inicio and t.encerrado_em < :fim";
        };
        return jdbc.sql("select * from (" + sql + ") r" + (pessoa == null ? "" : " where r.pessoa = :pessoa")
                        + " order by r.data, r.ref")
                .param("inicio", inicio)
                .param("fim", fim)
                .param("diaInicio", mes.atDay(1))
                .param("diaFim", mes.plusMonths(1).atDay(1))
                .params(pessoa == null ? Map.of() : Map.of("pessoa", pessoa))
                .query((rs, n) -> new Registro(
                        rs.getString("ref") != null
                                ? rs.getString("ref")
                                : referenciaCobranca(null, rs.getLong("cobranca_id")),
                        rs.getString("descricao"),
                        rs.getObject("pessoa", Long.class),
                        rs.getBigDecimal("valor"),
                        data(rs.getObject("data"))))
                .list();
    }

    /**
     * Rótulo de uma cobrança nos detalhes e no histórico: o código dela ou, se a Solução 360 ainda não devolveu um,
     * "Cobrança N". Montado aqui e não no SQL, porque {@code cobranca.codigo} é ascii_bin e misturá-lo com um literal
     * utf8mb4 na consulta exigiria conversão de charset.
     */
    static String referenciaCobranca(String codigo, long id) {
        return codigo != null ? codigo : "Cobrança " + id;
    }

    private LocalDate data(Object valor) {
        return switch (valor) {
            case null -> null;
            case java.sql.Date d -> d.toLocalDate();
            case LocalDate d -> d;
            case Timestamp t -> t.toInstant().atZone(fuso).toLocalDate();
            case java.time.LocalDateTime t ->
                t.atZone(java.time.ZoneOffset.UTC).withZoneSameInstant(fuso).toLocalDate();
            default -> null;
        };
    }
}

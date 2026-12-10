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
                "Associados que receberam a primeira cobrança no mês (da Em Conta ou, no histórico, do GDASH): é quando"
                        + " o associado fica ativo",
                "Cobranças (M12) e histórico do GDASH; pessoa = vendedor atual do associado"),
        RECEBIDO_PRIMEIRA_COBRANCA(
                "Recebido na 1ª cobrança",
                Unidade.REAIS,
                "Soma do principal pago (sem juros, multa e acréscimos) da primeira cobrança paga de cada associado,"
                        + " da Em Conta ou do GDASH, pela data de pagamento no mês",
                "Cobranças (M12) e histórico do GDASH; pessoa = vendedor atual do associado"),
        VALOR_RECEBIDO(
                "Valor recebido",
                Unidade.REAIS,
                "Soma do principal pago de todas as cobranças baixadas no mês, da Em Conta e do GDASH (separado de"
                        + " emitido e vencido)",
                "Cobranças (M12) e histórico do GDASH; pessoa = vendedor atual do associado"),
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

    /** De onde vem o registro: o sistema (Em Conta) ou o histórico importado do GDASH. */
    public enum Origem {
        EM_CONTA,
        GDASH
    }

    /** Recorte do painel: origem (nula = todas) e investidor/instituição do associado (nulo = todos). */
    public record Filtro(Origem origem, Long instituicaoId) {
        public static final Filtro TODOS = new Filtro(null, null);
    }

    /** Linha do detalhe: o registro que compõe o total. */
    public record Registro(
            String referencia, String descricao, Long pessoaId, BigDecimal valor, LocalDate data, Origem origem) {}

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
        return calcular(indicador, mes, pessoa, Filtro.TODOS);
    }

    @Transactional(readOnly = true)
    public Resultado calcular(Indicador indicador, YearMonth mes, Long pessoa, Filtro filtro) {
        List<Registro> registros = detalhe(indicador, mes, pessoa, filtro);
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
        return porPessoa(indicador, mes, Filtro.TODOS);
    }

    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> porPessoa(Indicador indicador, YearMonth mes, Filtro filtro) {
        Map<Long, BigDecimal> totais = new LinkedHashMap<>();
        detalhe(indicador, mes, null, filtro).stream()
                .filter(r -> r.pessoaId() != null)
                .forEach(r -> totais.merge(r.pessoaId(), r.valor(), BigDecimal::add));
        return totais;
    }

    /** Registros que compõem o total (para a quantidade, valor 1 por registro; na taxa, 1 = convertida). */
    @Transactional(readOnly = true)
    public List<Registro> detalhe(Indicador indicador, YearMonth mes, Long pessoa) {
        return detalhe(indicador, mes, pessoa, Filtro.TODOS);
    }

    /**
     * Cada consulta devolve ref, cobranca_id (só cobranças sem código), descrição, pessoa, valor, data, origem
     * ({@code EM_CONTA}/{@code GDASH}) e o associado (nulo onde não há, como no atendimento), para os recortes.
     */
    @Transactional(readOnly = true)
    public List<Registro> detalhe(Indicador indicador, YearMonth mes, Long pessoa, Filtro filtro) {
        Filtro f = filtro == null ? Filtro.TODOS : filtro;
        Timestamp inicio = Timestamp.from(mes.atDay(1).atStartOfDay(fuso).toInstant());
        Timestamp fim =
                Timestamp.from(mes.plusMonths(1).atDay(1).atStartOfDay(fuso).toInstant());
        String sql = switch (indicador) {
            case CONTRATOS_ASSINADOS ->
                "select concat('Contrato ', c.id) ref, null cobranca_id, a.nome descricao, "
                        + VENDEDOR.formatted("c.associado_id") + " pessoa, 1 valor, c.concluido_em data, 'EM_CONTA'"
                        + " origem, c.associado_id associado from contrato c join associado a on a.id ="
                        + " c.associado_id where c.tipo = 'ADESAO' and c.situacao = 'ASSINADO' and c.concluido_em"
                        + " >= :inicio and c.concluido_em < :fim";
            case OPORTUNIDADES_CONVERTIDAS ->
                "select concat('Oportunidade ', o.id) ref, null cobranca_id, o.nome descricao, o.responsavel_id"
                        + " pessoa, 1 valor, o.resultado_em data, if(o.gdash_id is null, 'EM_CONTA', 'GDASH') origem,"
                        + " o.associado_id associado from oportunidade o where o.etapa = 'ASSOCIADO'"
                        + " and o.resultado_em >= :inicio and o.resultado_em < :fim";
            case TAXA_CONVERSAO ->
                "select concat('Oportunidade ', o.id) ref, null cobranca_id, concat(o.nome, ' — ', o.etapa)"
                        + " descricao, o.responsavel_id pessoa, if(o.etapa = 'ASSOCIADO', 1, 0) valor, o.resultado_em"
                        + " data, if(o.gdash_id is null, 'EM_CONTA', 'GDASH') origem, o.associado_id associado"
                        + " from oportunidade o where o.etapa in ('ASSOCIADO', 'PERDIDO', 'NAO_ENCAIXA')"
                        + " and o.resultado_em >= :inicio and o.resultado_em < :fim";
            case ASSOCIADOS_ATIVADOS ->
                // Ativação: a primeira cobrança recebida (da Em Conta ou, no histórico, do GDASH).
                "with primeiras as (select associado_id, d, o, row_number() over (partition by associado_id"
                        + " order by d, o) n from (select c.associado_id, c.criada_em d, 'EM_CONTA' o from cobranca c"
                        + " where c.valor > 0 and c.situacao not in ('PROCESSANDO', 'FALHA', 'CANCELADA') union all"
                        + " select g.associado_id, coalesce(g.criada_gdash_em, timestamp(g.vencimento)) d, 'GDASH' o"
                        + " from cobranca_gdash g where coalesce(g.criada_gdash_em, g.vencimento) is not null) u)"
                        + " select concat('Associado ', a.id) ref, null cobranca_id, a.nome descricao, "
                        + VENDEDOR.formatted("a.id") + " pessoa, 1 valor, p.d data, p.o origem, a.id associado"
                        + " from associado a join primeiras p on p.associado_id = a.id and p.n = 1"
                        + " where p.d >= :inicio and p.d < :fim";
            case RECEBIDO_PRIMEIRA_COBRANCA ->
                // A primeira paga de cada associado entre as da Em Conta e as do GDASH, pela data de pagamento.
                "with pagas as (select x.*, row_number() over (partition by x.associado_id order by x.data, x.o,"
                        + " x.id) n from (" + PAGAS_EM_CONTA + " where c.situacao = 'PAGA' and " + PRINCIPAL
                        + " > 0 union all " + PAGAS_GDASH + ") x) select p.ref, p.cobranca_id, a.nome descricao, "
                        + VENDEDOR.formatted("p.associado_id") + " pessoa, p.valor, p.data, p.o origem,"
                        + " p.associado_id associado from pagas p join associado a on a.id = p.associado_id"
                        + " where p.n = 1 and p.data >= :diaInicio and p.data < :diaFim";
            case VALOR_RECEBIDO ->
                "select p.ref, p.cobranca_id, a.nome descricao, " + VENDEDOR.formatted("p.associado_id")
                        + " pessoa, p.valor, p.data, p.o origem, p.associado_id associado from (" + PAGAS_EM_CONTA
                        + " where c.situacao in ('PAGA', 'PARCIAL') union all " + PAGAS_GDASH + ") p join associado a"
                        + " on a.id = p.associado_id where p.data >= :diaInicio and p.data < :diaFim";
            case ATENDIMENTOS_ENCERRADOS ->
                "select concat('ATD-', lpad(t.id, 6, '0')) ref, null cobranca_id, coalesce(ct.nome_perfil,"
                        + " 'Contato') descricao, t.responsavel_id pessoa, 1 valor, t.encerrado_em data, 'EM_CONTA'"
                        + " origem, null associado from atd_atendimento t join atd_conversa v on v.id ="
                        + " t.conversa_id join atd_contato ct on ct.id = v.contato_id where t.situacao = 'ENCERRADO'"
                        + " and t.encerrado_em >= :inicio and t.encerrado_em < :fim";
        };
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new java.util.HashMap<>();
        if (pessoa != null) {
            where.append(" and r.pessoa = :pessoa");
            params.put("pessoa", pessoa);
        }
        if (f.origem() != null) {
            where.append(" and r.origem = :origem");
            params.put("origem", f.origem().name());
        }
        if (f.instituicaoId() != null) {
            where.append(" and r.associado in (select i.id from associado i where i.instituicao_id = :instituicao)");
            params.put("instituicao", f.instituicaoId());
        }
        return jdbc.sql("select * from (" + sql + ") r" + where + " order by r.data, r.ref")
                .param("inicio", inicio)
                .param("fim", fim)
                .param("diaInicio", mes.atDay(1))
                .param("diaFim", mes.plusMonths(1).atDay(1))
                .params(params)
                .query((rs, n) -> {
                    Origem origem = Origem.valueOf(rs.getString("origem"));
                    String ref = rs.getString("ref");
                    return new Registro(
                            origem == Origem.GDASH
                                            && rs.getObject("cobranca_id") == null
                                            && ref != null
                                            && !ref.startsWith("Associado ")
                                            && !ref.startsWith("Oportunidade ")
                                    ? "GDASH " + ref
                                    : ref != null ? ref : referenciaCobranca(null, rs.getLong("cobranca_id")),
                            rs.getString("descricao"),
                            rs.getObject("pessoa", Long.class),
                            rs.getBigDecimal("valor"),
                            data(rs.getObject("data")),
                            origem);
                })
                .list();
    }

    /** Cobranças da Em Conta baixadas (completar com o filtro de situação): principal pago pela data da baixa. */
    private static final String PAGAS_EM_CONTA = "select c.associado_id, c.codigo ref, c.id cobranca_id, c.id,"
            + " 'EM_CONTA' o, c.data_baixa data, " + PRINCIPAL + " valor from cobranca c";

    /**
     * Cobranças históricas do GDASH pagas: o principal é o pago menos multas e juros (a baixa manual, quando houver,
     * prevalece), pela data de pagamento.
     */
    private static final String PAGAS_GDASH = "select g.associado_id, g.gdash_id ref, null cobranca_id, g.id,"
            + " 'GDASH' o, coalesce(g.baixa_manual_em, g.pagamento) data, coalesce(g.baixa_manual_valor, g.valor_pago,"
            + " 0) - coalesce(g.multas_juros, 0) valor from cobranca_gdash g where g.situacao = 'PAGA'"
            + " and coalesce(g.baixa_manual_em, g.pagamento) is not null";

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

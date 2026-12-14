package br.com.emconta.faturamento.inadimplencia;

import br.com.emconta.faturamento.faturas.FalhaFaturas;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Cartao;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Filtro;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Origem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Indicadores do acompanhamento de inadimplência (etapa 6). Cada um informa período, fórmula, fonte e data de
 * atualização (RN-BI-02) e usa os filtros do quadro que fazem sentido para ele (RN-BI-03), descritos em
 * {@link Meta#filtros}:
 *
 * <ul>
 *   <li>a carteira atual e a visão por responsável usam todos os filtros do quadro (são o próprio quadro);
 *   <li>os indicadores do período usam busca, investidor, usina e responsável (os casos do filtro); a origem vale
 *       para os valores recebidos;
 *   <li>a taxa de recuperação e a evolução mensal usam a foto diária, que só separa investidor e origem.
 * </ul>
 *
 * "Recebido de casos de inadimplência": pagamento de cobrança vencida (Em Conta: valor pago na data de compensação
 * ou de baixa; GDASH: baixa manual, senão o valor pago, na data de pagamento) de um associado com caso aberto naquele
 * dia.
 */
@Service
public class IndicadoresInadimplencia {

    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");
    private static final int MAXIMO_DIAS = 3700;

    @Schema(name = "MetaIndicadorInadimplencia")
    public record Meta(
            String titulo,
            LocalDate de,
            LocalDate ate,
            String formula,
            String fonte,
            String filtros,
            Instant atualizadoEm) {}

    @Schema(name = "ValorIndicadorInadimplencia")
    public record Valor(String rotulo, long quantidade, BigDecimal valor) {}

    @Schema(name = "CarteiraIndicadorInadimplencia")
    public record Carteira(Meta meta, List<Valor> porColuna, List<Valor> porFaixa, long casos, BigDecimal total) {}

    @Schema(name = "RegularizadosIndicadorInadimplencia")
    public record Regularizados(Meta meta, long casos, BigDecimal valor, Double diasMedios) {}

    @Schema(name = "PromessasIndicadorInadimplencia")
    public record Promessas(
            Meta meta, long feitas, long cumpridas, long descumpridas, long pendentes, Double percentualCumpridas) {}

    @Schema(name = "AcordosIndicadorInadimplencia")
    public record Acordos(
            Meta meta,
            long feitos,
            BigDecimal valorAcordado,
            long parcelasPagasNoPrazo,
            long parcelasPagasComAtraso,
            long parcelasEmAtraso,
            BigDecimal valorRecuperado) {}

    @Schema(name = "AcoesIndicadorInadimplencia")
    public record Acoes(Meta meta, List<Valor> porAcao, BigDecimal custoTotal) {}

    @Schema(name = "ContatosIndicadorInadimplencia")
    public record Contatos(
            Meta meta,
            List<Valor> porCanal,
            List<Valor> porResultado,
            long contatarPrevistos,
            long contatarFeitos,
            Double cobertura) {}

    @Schema(name = "ResponsavelIndicadorInadimplencia")
    public record Responsavel(Long responsavelId, long casos, BigDecimal valor, long regularizados) {}

    @Schema(name = "ResponsaveisIndicadorInadimplencia")
    public record Responsaveis(Meta meta, List<Responsavel> linhas) {}

    @Schema(name = "RecuperacaoIndicadorInadimplencia")
    public record Recuperacao(
            Meta meta, BigDecimal recebido, BigDecimal vencidoInicio, Double taxa, String observacao) {}

    @Schema(name = "MesIndicadorInadimplencia")
    public record Mes(
            String mes,
            BigDecimal totalVencido,
            Long casosAbertos,
            BigDecimal recebido,
            BigDecimal vencidoInicio,
            Double taxa) {}

    @Schema(name = "EvolucaoIndicadorInadimplencia")
    public record Evolucao(Meta meta, LocalDate inicioSerie, List<Mes> meses) {}

    @Schema(name = "IndicadoresIndicadorInadimplencia")
    public record Indicadores(
            LocalDate de,
            LocalDate ate,
            Carteira carteira,
            Regularizados regularizados,
            Promessas promessas,
            Acordos acordos,
            Acoes acoes,
            Contatos contatos,
            Responsaveis responsaveis,
            Recuperacao recuperacao,
            Evolucao evolucao) {}

    private static final String TODOS = "Todos os filtros do quadro";
    private static final String DO_PERIODO =
            "Busca, investidor, usina e responsável (casos do filtro); a origem vale para os valores recebidos";
    private static final String DA_FOTO = "Investidor e origem (a foto diária não guarda os demais)";

    private final JdbcClient jdbc;
    private final Inadimplencia inadimplencia;
    private final Clock clock;

    IndicadoresInadimplencia(JdbcClient jdbc, Inadimplencia inadimplencia, Clock clock) {
        this.jdbc = jdbc;
        this.inadimplencia = inadimplencia;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Indicadores calcular(LocalDate de, LocalDate ate, Filtro filtro) {
        Filtro f = filtro == null ? Filtro.vazio() : filtro;
        LocalDate hoje = LocalDate.ofInstant(clock.instant(), FUSO);
        if (de == null || ate == null || ate.isBefore(de)) {
            throw FalhaFaturas.camposInvalidos(Map.of("de", "Informe um período válido (de até)."));
        }
        if (ChronoUnit.DAYS.between(de, ate) > MAXIMO_DIAS) {
            throw FalhaFaturas.camposInvalidos(Map.of("de", "Use um período de até 10 anos."));
        }
        Instant agora = clock.instant();
        List<Cartao> cartoes = inadimplencia.quadro(f).cartoes();
        Optional<List<Long>> casos = casosDoFiltro(f);
        return new Indicadores(
                de,
                ate,
                carteira(cartoes, hoje, agora),
                regularizados(de, ate, casos, f.origem(), agora),
                promessas(de, ate, casos, hoje, agora),
                acordos(de, ate, casos, hoje, agora),
                acoes(de, ate, casos, agora),
                contatos(de, ate, casos, agora),
                responsaveis(cartoes, de, ate, casos, hoje, agora),
                recuperacao(de, ate, casos, f, agora),
                evolucao(de, ate, casos, f, hoje, agora));
    }

    // ------------------------------------------------------------------ 1. carteira atual

    private Carteira carteira(List<Cartao> cartoes, LocalDate hoje, Instant agora) {
        Map<Coluna, long[]> qtd = new LinkedHashMap<>();
        Map<Coluna, BigDecimal> val = new LinkedHashMap<>();
        for (Coluna c : Coluna.values()) {
            qtd.put(c, new long[1]);
            val.put(c, BigDecimal.ZERO);
        }
        String[] faixas = {"0 a 30 dias", "31 a 60 dias", "61 a 180 dias", "181 dias ou mais"};
        long[] fq = new long[4];
        BigDecimal[] fv = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        BigDecimal total = BigDecimal.ZERO;
        for (Cartao c : cartoes) {
            qtd.get(c.coluna())[0]++;
            val.merge(c.coluna(), c.totalVencido(), BigDecimal::add);
            int i = c.dias() <= 30 ? 0 : c.dias() <= 60 ? 1 : c.dias() <= 180 ? 2 : 3;
            fq[i]++;
            fv[i] = fv[i].add(c.totalVencido());
            total = total.add(c.totalVencido());
        }
        List<Valor> porColuna = new ArrayList<>();
        qtd.forEach((c, n) -> porColuna.add(new Valor(c.rotulo(), n[0], val.get(c))));
        List<Valor> porFaixa = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            porFaixa.add(new Valor(faixas[i], fq[i], fv[i]));
        }
        return new Carteira(
                new Meta(
                        "Carteira em atraso",
                        hoje,
                        hoje,
                        "Casos abertos e soma do valor vencido (Em Conta + GDASH), por coluna e por faixa de dias desde"
                                + " o vencimento mais antigo (D+n)",
                        "Quadro de inadimplência (casos abertos e cobranças vencidas), no momento da consulta",
                        TODOS,
                        agora),
                porColuna,
                porFaixa,
                cartoes.size(),
                total);
    }

    // ------------------------------------------------------------------ 2. regularizados

    private Regularizados regularizados(
            LocalDate de, LocalDate ate, Optional<List<Long>> casos, Origem origem, Instant agora) {
        List<Map<String, Object>> linhas = jdbc.sql("select c.id, c.aberto_em, c.encerrado_em from inad_caso c"
                        + " where c.situacao = 'REGULARIZADO' and c.encerrado_em >= :de and c.encerrado_em < :ate1"
                        + restricao("c.id", casos))
                .params(periodo(de, ate))
                .params(ids(casos))
                .query()
                .listOfRows();
        List<Long> regularizados = linhas.stream().map(l -> numero(l.get("id"))).toList();
        double dias = linhas.stream()
                .mapToDouble(
                        l -> ChronoUnit.MINUTES.between(momento(l.get("aberto_em")), momento(l.get("encerrado_em")))
                                / 1440.0)
                .average()
                .orElse(Double.NaN);
        BigDecimal valor =
                regularizados.isEmpty() ? BigDecimal.ZERO : recebido(de, ate, Optional.of(regularizados), origem);
        return new Regularizados(
                new Meta(
                        "Regularizados no período",
                        de,
                        ate,
                        "Casos que saíram do quadro por pagamento (regularizados) no período; valor = recebido no"
                                + " período desses casos; tempo médio = média de (encerramento − abertura), em dias",
                        "Casos de inadimplência (abertura e encerramento) e pagamentos das cobranças Em Conta e GDASH",
                        DO_PERIODO,
                        agora),
                regularizados.size(),
                valor,
                Double.isNaN(dias) ? null : arredondar(dias));
    }

    // ------------------------------------------------------------------ 3. promessas

    private Promessas promessas(
            LocalDate de, LocalDate ate, Optional<List<Long>> casos, LocalDate hoje, Instant agora) {
        List<Map<String, Object>> feitas = jdbc.sql("select e.caso_id, e.data_referencia, e.ocorrido_em"
                        + " from inad_evento e where e.tipo = 'CONTATO' and e.resultado = 'PROMESSA_PAGAMENTO'"
                        + " and e.ocorrido_em >= :de and e.ocorrido_em < :ate1" + restricao("e.caso_id", casos))
                .params(periodo(de, ate))
                .params(ids(casos))
                .query()
                .listOfRows();
        long cumpridas = 0;
        long descumpridas = 0;
        long pendentes = 0;
        for (Map<String, Object> p : feitas) {
            long caso = numero(p.get("caso_id"));
            LocalDate prometida = data(p.get("data_referencia"));
            Object feita = p.get("ocorrido_em");
            // Cumprida: "Pagou" registrado ou o caso regularizado entre a promessa e o fim do dia prometido.
            boolean cumprida =
                    jdbc.sql("select count(*) from inad_evento e where e.caso_id = :c and e.ocorrido_em >= :feita"
                                            + " and e.ocorrido_em < :limite and ((e.tipo = 'CONTATO' and e.resultado = 'PAGOU')"
                                            + " or e.tipo = 'REGULARIZADO')")
                                    .param("c", caso)
                                    .param("feita", feita)
                                    .param("limite", prometida.plusDays(1))
                                    .query(Long.class)
                                    .single()
                            > 0;
            if (cumprida) {
                cumpridas++;
            } else if (prometida.isBefore(hoje)) {
                descumpridas++;
            } else {
                pendentes++;
            }
        }
        long decididas = cumpridas + descumpridas;
        return new Promessas(
                new Meta(
                        "Promessas de pagamento",
                        de,
                        ate,
                        "Promessas registradas no período; cumprida = \"Pagou\" ou caso regularizado até o fim do dia"
                                + " prometido; % = cumpridas ÷ (cumpridas + descumpridas); pendentes = data ainda não"
                                + " passou",
                        "Contatos registrados nos casos de inadimplência",
                        DO_PERIODO,
                        agora),
                feitas.size(),
                cumpridas,
                descumpridas,
                pendentes,
                decididas == 0 ? null : percentual(cumpridas, decididas));
    }

    // ------------------------------------------------------------------ 4. acordos

    private Acordos acordos(LocalDate de, LocalDate ate, Optional<List<Long>> casos, LocalDate hoje, Instant agora) {
        Map<String, Object> feitos = jdbc.sql("select count(*) n, coalesce(sum(e.valor), 0) v from inad_evento e"
                        + " where e.tipo = 'ACAO' and e.acao = 'ACORDO' and e.ocorrido_em >= :de"
                        + " and e.ocorrido_em < :ate1" + restricao("e.caso_id", casos))
                .params(periodo(de, ate))
                .params(ids(casos))
                .query()
                .singleRow();
        Map<String, Object> parcelas = jdbc.sql("select"
                        + " coalesce(sum(case when p.paga_em is not null and p.paga_em <= p.vencimento then 1 else 0 end), 0) prazo,"
                        + " coalesce(sum(case when p.paga_em is not null and p.paga_em > p.vencimento then 1 else 0 end), 0) atraso,"
                        + " coalesce(sum(case when p.paga_em is null and p.vencimento < :hoje then 1 else 0 end), 0) abertas"
                        + " from inad_parcela p where p.vencimento between :de and :ate"
                        + restricao("p.caso_id", casos))
                .param("de", de)
                .param("ate", ate)
                .param("hoje", hoje)
                .params(ids(casos))
                .query()
                .singleRow();
        BigDecimal recuperado = jdbc.sql("select coalesce(sum(p.valor), 0) from inad_parcela p"
                        + " where p.paga_em between :de and :ate" + restricao("p.caso_id", casos))
                .param("de", de)
                .param("ate", ate)
                .params(ids(casos))
                .query(BigDecimal.class)
                .single();
        return new Acordos(
                new Meta(
                        "Acordos",
                        de,
                        ate,
                        "Acordos feitos no período e o total acordado; das parcelas com vencimento no período: pagas no"
                                + " prazo (\"Pagou\" até o vencimento), pagas com atraso e em atraso (sem \"Pagou\");"
                                + " recuperado = soma das parcelas com \"Pagou\" no período",
                        "Ações de acordo e parcelas registradas nos casos de inadimplência",
                        DO_PERIODO,
                        agora),
                numero(feitos.get("n")),
                decimal(feitos.get("v")),
                numero(parcelas.get("prazo")),
                numero(parcelas.get("atraso")),
                numero(parcelas.get("abertas")),
                recuperado);
    }

    // ------------------------------------------------------------------ 5. ações

    private Acoes acoes(LocalDate de, LocalDate ate, Optional<List<Long>> casos, Instant agora) {
        List<Valor> porAcao = jdbc.sql("select e.acao, count(*) n, coalesce(sum(case when e.acao = 'ACORDO' then 0"
                        + " else e.valor end), 0) v from inad_evento e where e.tipo = 'ACAO' and e.ocorrido_em >= :de"
                        + " and e.ocorrido_em < :ate1" + restricao("e.caso_id", casos)
                        + " group by e.acao order by e.acao")
                .params(periodo(de, ate))
                .params(ids(casos))
                .query((rs, n) -> new Valor(rs.getString("acao"), rs.getLong("n"), rs.getBigDecimal("v")))
                .list();
        BigDecimal custo = porAcao.stream().map(Valor::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Acoes(
                new Meta(
                        "Ações",
                        de,
                        ate,
                        "Ações registradas no período (protesto, negativação, exclusão da usina, ajuizamento, acordo,"
                                + " retiradas e outras), com a soma do custo informado (o valor do acordo não é custo)",
                        "Ações registradas nos casos de inadimplência",
                        DO_PERIODO,
                        agora),
                porAcao,
                custo);
    }

    // ------------------------------------------------------------------ 6. contatos

    private Contatos contatos(LocalDate de, LocalDate ate, Optional<List<Long>> casos, Instant agora) {
        String base = " from inad_evento e where e.tipo = 'CONTATO' and e.ocorrido_em >= :de and e.ocorrido_em < :ate1"
                + restricao("e.caso_id", casos);
        List<Valor> porCanal = jdbc.sql("select e.canal r, count(*) n" + base + " group by e.canal order by e.canal")
                .params(periodo(de, ate))
                .params(ids(casos))
                .query((rs, n) -> new Valor(rs.getString("r"), rs.getLong("n"), null))
                .list();
        List<Valor> porResultado = jdbc.sql(
                        "select e.resultado r, count(*) n" + base + " group by e.resultado order by e.resultado")
                .params(periodo(de, ate))
                .params(ids(casos))
                .query((rs, n) -> new Valor(rs.getString("r"), rs.getLong("n"), null))
                .list();
        // Cobertura: dos casos que estavam para contatar no dia (foto diária), quantos tiveram contato no mesmo dia.
        Map<String, Object> cobertura = jdbc.sql("select count(*) previstos, coalesce(sum(case when exists (select 1"
                        + " from inad_evento e where e.caso_id = f.caso_id and e.tipo = 'CONTATO'"
                        + " and e.ocorrido_em >= f.data and e.ocorrido_em < date_add(f.data, interval 1 day))"
                        + " then 1 else 0 end), 0) feitos from inad_foto_contatar f where f.data between :de and :ate"
                        + restricao("f.caso_id", casos))
                .param("de", de)
                .param("ate", ate)
                .params(ids(casos))
                .query()
                .singleRow();
        long previstos = numero(cobertura.get("previstos"));
        long feitos = numero(cobertura.get("feitos"));
        return new Contatos(
                new Meta(
                        "Contatos",
                        de,
                        ate,
                        "Contatos registrados no período por canal e por resultado; cobertura do \"Contatar hoje\" ="
                                + " casos contatados no dia ÷ casos que estavam para contatar naquele dia (dias úteis com"
                                + " foto)",
                        "Contatos registrados nos casos e foto diária da carteira (a partir da implantação da foto)",
                        DO_PERIODO,
                        agora),
                porCanal,
                porResultado,
                previstos,
                feitos,
                previstos == 0 ? null : percentual(feitos, previstos));
    }

    // ------------------------------------------------------------------ 7. por responsável

    private Responsaveis responsaveis(
            List<Cartao> cartoes,
            LocalDate de,
            LocalDate ate,
            Optional<List<Long>> casos,
            LocalDate hoje,
            Instant agora) {
        Map<Long, long[]> qtd = new LinkedHashMap<>();
        Map<Long, BigDecimal> val = new HashMap<>();
        for (Cartao c : cartoes) {
            Long r = c.responsavelId() == null ? -1L : c.responsavelId();
            qtd.computeIfAbsent(r, k -> new long[1])[0]++;
            val.merge(r, c.totalVencido(), BigDecimal::add);
        }
        Map<Long, Long> regularizados = jdbc
                .sql("select coalesce(c.responsavel_id, -1) r, count(*) n from inad_caso c"
                        + " where c.situacao = 'REGULARIZADO' and c.encerrado_em >= :de and c.encerrado_em < :ate1"
                        + restricao("c.id", casos) + " group by coalesce(c.responsavel_id, -1)")
                .params(periodo(de, ate))
                .params(ids(casos))
                .query((rs, n) -> Map.entry(rs.getLong("r"), rs.getLong("n")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        regularizados.keySet().forEach(r -> qtd.putIfAbsent(r, new long[1]));
        List<Responsavel> linhas = new ArrayList<>();
        qtd.forEach((r, n) -> linhas.add(new Responsavel(
                r == -1L ? null : r, n[0], val.getOrDefault(r, BigDecimal.ZERO), regularizados.getOrDefault(r, 0L))));
        linhas.sort((a, b) -> b.valor().compareTo(a.valor()));
        return new Responsaveis(
                new Meta(
                        "Por responsável",
                        de,
                        ate,
                        "Casos abertos e valor vencido de cada responsável hoje (" + hoje + "); regularizados = casos"
                                + " do responsável que saíram por pagamento no período; sem responsável numa linha própria",
                        "Quadro de inadimplência e casos regularizados",
                        TODOS + " (carteira); " + DO_PERIODO + " (regularizados)",
                        agora),
                linhas);
    }

    // ------------------------------------------------------------------ 8. taxa de recuperação

    private Recuperacao recuperacao(LocalDate de, LocalDate ate, Optional<List<Long>> casos, Filtro f, Instant agora) {
        BigDecimal recebido = recebido(de, ate, casos, f.origem());
        BigDecimal inicio = vencidoNaFoto(de, f);
        Double taxa = inicio == null || inicio.signum() == 0
                ? null
                : recebido.multiply(BigDecimal.valueOf(100))
                        .divide(inicio, 2, RoundingMode.HALF_UP)
                        .doubleValue();
        String observacao = inicio == null
                ? "Sem foto da carteira em " + de + ": a taxa só existe a partir da implantação da foto diária."
                : inicio.signum() == 0 ? "Nada vencido em aberto no início do período." : null;
        return new Recuperacao(
                new Meta(
                        "Taxa de recuperação",
                        de,
                        ate,
                        "Valor recebido de casos de inadimplência no período ÷ valor vencido em aberto no início do"
                                + " período (foto do dia " + de + "), em %",
                        "Pagamentos das cobranças Em Conta e GDASH de associados com caso aberto no dia do pagamento;"
                                + " foto diária da carteira",
                        DA_FOTO + " no denominador; " + DO_PERIODO + " no recebido",
                        agora),
                recebido,
                inicio,
                taxa,
                observacao);
    }

    // ------------------------------------------------------------------ 9. evolução mensal

    private Evolucao evolucao(
            LocalDate de, LocalDate ate, Optional<List<Long>> casos, Filtro f, LocalDate hoje, Instant agora) {
        LocalDate inicioSerie = primeiraData(jdbc.sql("select min(data) from inad_foto")
                .query((rs, n) -> rs.getObject(1, LocalDate.class))
                .list());
        List<Mes> meses = new ArrayList<>();
        for (YearMonth m = YearMonth.from(de); !m.isAfter(YearMonth.from(ate)); m = m.plusMonths(1)) {
            LocalDate primeiro = m.atDay(1);
            LocalDate ultimo = m.atEndOfMonth().isAfter(hoje) ? hoje : m.atEndOfMonth();
            if (primeiro.isAfter(hoje)) {
                break;
            }
            LocalDate ultimaFoto = primeiraData(jdbc.sql("select max(data) from inad_foto where data between :a and :b")
                    .param("a", primeiro)
                    .param("b", ultimo)
                    .query((rs, n) -> rs.getObject(1, LocalDate.class))
                    .list());
            BigDecimal total = ultimaFoto == null ? null : vencidoNaFoto(ultimaFoto, f);
            Long abertos = ultimaFoto == null ? null : casosNaFoto(ultimaFoto, f);
            BigDecimal recebido = recebido(primeiro, ultimo, casos, f.origem());
            BigDecimal inicio = vencidoNaFoto(primeiro, f);
            Double taxa = inicio == null || inicio.signum() == 0
                    ? null
                    : recebido.multiply(BigDecimal.valueOf(100))
                            .divide(inicio, 2, RoundingMode.HALF_UP)
                            .doubleValue();
            meses.add(new Mes(m.toString(), total, abertos, recebido, inicio, taxa));
        }
        return new Evolucao(
                new Meta(
                        "Evolução mensal",
                        de,
                        ate,
                        "Por mês: total vencido e casos abertos da última foto do mês; recebido no mês; taxa ="
                                + " recebido no mês ÷ vencido na foto do primeiro dia do mês, em %. Mês sem foto fica"
                                + " sem dado (a série começa na implantação da foto diária)",
                        "Foto diária da carteira e pagamentos das cobranças Em Conta e GDASH",
                        DA_FOTO + " (foto); " + DO_PERIODO + " (recebido)",
                        agora),
                inicioSerie,
                meses);
    }

    // ------------------------------------------------------------------ apoio

    /** Valor recebido de casos de inadimplência (ver a classe). Casos vazio: sem restrição. */
    BigDecimal recebido(LocalDate de, LocalDate ate, Optional<List<Long>> casos, Origem origem) {
        return jdbc.sql("select coalesce(sum(p.valor), 0) from ("
                        + " select c.associado_id, coalesce(c.data_compensacao, c.data_baixa) dia, c.valor_pago valor,"
                        + " 'EM_CONTA' origem, c.vencimento from cobranca c where c.valor_pago is not null"
                        + " and coalesce(c.data_compensacao, c.data_baixa) is not null"
                        + " union all select g.associado_id, coalesce(g.baixa_manual_em, g.pagamento),"
                        + " coalesce(g.baixa_manual_valor, g.valor_pago, g.valor_total), 'GDASH', g.vencimento"
                        + " from cobranca_gdash g where g.situacao = 'PAGA'"
                        + " and coalesce(g.baixa_manual_em, g.pagamento) is not null) p"
                        + " where p.dia between :de and :ate and p.vencimento < p.dia"
                        + (origem == null ? "" : " and p.origem = :origem")
                        + " and exists (select 1 from inad_caso k where k.associado_id = p.associado_id"
                        + " and date(k.aberto_em) <= p.dia and (k.encerrado_em is null or date(k.encerrado_em) >= p.dia)"
                        + restricao("k.id", casos) + ")")
                .param("de", de)
                .param("ate", ate)
                .params(origem == null ? Map.of() : Map.of("origem", origem.name()))
                .params(ids(casos))
                .query(BigDecimal.class)
                .single();
    }

    /** Valor vencido na foto do dia; nulo se não houve foto nesse dia. */
    private BigDecimal vencidoNaFoto(LocalDate dia, Filtro f) {
        boolean existe = jdbc.sql("select count(*) from inad_foto where data = :d")
                        .param("d", dia)
                        .query(Long.class)
                        .single()
                > 0;
        if (!existe) {
            return null;
        }
        return jdbc.sql("select coalesce(sum(valor), 0) from inad_foto where data = :d and origem = :o"
                        + (f.instituicaoId() == null ? "" : " and instituicao_id = :i"))
                .param("d", dia)
                .param("o", f.origem() == null ? "TOTAL" : f.origem().name())
                .params(f.instituicaoId() == null ? Map.of() : Map.of("i", f.instituicaoId()))
                .query(BigDecimal.class)
                .single();
    }

    private Long casosNaFoto(LocalDate dia, Filtro f) {
        return jdbc.sql("select coalesce(sum(quantidade), 0) from inad_foto where data = :d and origem = :o"
                        + (f.instituicaoId() == null ? "" : " and instituicao_id = :i"))
                .param("d", dia)
                .param("o", f.origem() == null ? "TOTAL" : f.origem().name())
                .params(f.instituicaoId() == null ? Map.of() : Map.of("i", f.instituicaoId()))
                .query(Long.class)
                .single();
    }

    /** Casos (abertos ou não) da busca, investidor, usina e responsável; vazio = sem restrição. */
    private Optional<List<Long>> casosDoFiltro(Filtro f) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        if (f.busca() != null && !f.busca().isBlank()) {
            condicoes.add("(lower(a.nome) like :busca or exists (select 1 from unidade_consumidora u"
                    + " where u.associado_id = a.id and u.numero like :busca))");
            params.put("busca", "%" + f.busca().strip().toLowerCase(Locale.ROOT).replace("%", "") + "%");
        }
        if (f.instituicaoId() != null) {
            condicoes.add("a.instituicao_id = :inst");
            params.put("inst", f.instituicaoId());
        }
        if (f.usinaId() != null) {
            condicoes.add("exists (select 1 from vinculo_uc_usina v where v.associado_id = a.id and v.fim is null"
                    + " and v.usina_id = :usina)");
            params.put("usina", f.usinaId());
        }
        if (f.semResponsavel()) {
            condicoes.add("c.responsavel_id is null");
        } else if (f.responsavelId() != null) {
            condicoes.add("c.responsavel_id = :resp");
            params.put("resp", f.responsavelId());
        }
        if (condicoes.isEmpty()) {
            return Optional.empty();
        }
        List<Long> ids = jdbc.sql("select c.id from inad_caso c join associado a on a.id = c.associado_id where "
                        + String.join(" and ", condicoes))
                .params(params)
                .query(Long.class)
                .list();
        return Optional.of(ids.isEmpty() ? List.of(-1L) : ids);
    }

    private static String restricao(String coluna, Optional<List<Long>> casos) {
        return casos.isPresent() ? " and " + coluna + " in (:casos)" : "";
    }

    private static Map<String, Object> ids(Optional<List<Long>> casos) {
        return casos.<Map<String, Object>>map(l -> Map.of("casos", l)).orElse(Map.of());
    }

    private static Map<String, Object> periodo(LocalDate de, LocalDate ate) {
        return Map.of("de", de, "ate1", ate.plusDays(1));
    }

    private static long numero(Object v) {
        return v == null ? 0 : ((Number) v).longValue();
    }

    private static BigDecimal decimal(Object v) {
        return v == null ? BigDecimal.ZERO : new BigDecimal(v.toString());
    }

    private static LocalDate primeiraData(List<LocalDate> lista) {
        return lista.isEmpty() ? null : lista.getFirst();
    }

    private static Instant momento(Object v) {
        return v instanceof java.sql.Timestamp t
                ? t.toInstant()
                : ((java.time.LocalDateTime) v).atZone(ZoneId.systemDefault()).toInstant();
    }

    private static LocalDate data(Object v) {
        return v instanceof LocalDate d ? d : ((java.sql.Date) v).toLocalDate();
    }

    private static double percentual(long parte, long total) {
        return arredondar(parte * 100.0 / total);
    }

    private static double arredondar(double v) {
        return Math.round(v * 100) / 100.0;
    }
}

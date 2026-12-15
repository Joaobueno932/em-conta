package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.faturamento.cobrancas.Cobrancas.Cobranca;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Detalhe;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Situacao;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import br.com.emconta.integracoes.FalhaS360;
import br.com.emconta.integracoes.PagamentosS360;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lista, detalhe, PDF e exportação das cobranças. */
@Service
public class ConsultaCobrancas {

    public static final int TAMANHO_MAXIMO = 100;

    private final JdbcClient jdbc;
    private final RegistroCobrancas registro;
    private final PagamentosS360 s360;

    ConsultaCobrancas(JdbcClient jdbc, RegistroCobrancas registro, PagamentosS360 s360) {
        this.jdbc = jdbc;
        this.registro = registro;
        this.s360 = s360;
    }

    /** Período pelo vencimento (ou pela geração, enquanto não há registro). */
    public record Filtro(
            LocalDate inicio,
            LocalDate fim,
            List<Situacao> situacoes,
            Long associadoId,
            Long ucId,
            YearMonth competencia,
            String busca,
            Long instituicaoId) {

        public Filtro(
                LocalDate inicio,
                LocalDate fim,
                List<Situacao> situacoes,
                Long associadoId,
                Long ucId,
                YearMonth competencia,
                String busca) {
            this(inicio, fim, situacoes, associadoId, ucId, competencia, busca, null);
        }
    }

    /** Somas das cobranças do filtro (canceladas fora). Recebido não inclui renegociadas. */
    public record Resumo(BigDecimal emitido, BigDecimal recebido, BigDecimal aberto, BigDecimal vencido) {}

    public record Pagina(List<Cobranca> itens, long total, Resumo resumo) {}

    @Transactional(readOnly = true)
    public Pagina listar(Filtro f, int pagina, int tamanho) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> p = new HashMap<>();
        if (f.inicio() != null) {
            where.append(" and c.vencimento >= :inicio");
            p.put("inicio", f.inicio());
        }
        if (f.fim() != null) {
            where.append(" and c.vencimento <= :fim");
            p.put("fim", f.fim());
        }
        if (f.situacoes() != null && !f.situacoes().isEmpty()) {
            where.append(" and c.situacao in (:situacoes)");
            p.put("situacoes", f.situacoes().stream().map(Enum::name).toList());
        }
        if (f.associadoId() != null) {
            where.append(" and c.associado_id = :associado");
            p.put("associado", f.associadoId());
        }
        if (f.ucId() != null) {
            where.append(" and c.uc_id = :uc");
            p.put("uc", f.ucId());
        }
        if (f.competencia() != null) {
            where.append(" and c.competencia = :competencia");
            p.put("competencia", f.competencia().toString());
        }
        if (f.instituicaoId() != null) {
            where.append(" and c.associado_id in (select i.id from associado i where i.instituicao_id = :instituicao)");
            p.put("instituicao", f.instituicaoId());
        }
        if (f.busca() != null && f.busca().strip().length() >= 2) {
            where.append(" and (c.codigo like :busca escape '!' or c.associado_id in"
                    + " (select a.id from associado a where a.nome like :busca escape '!'))");
            p.put(
                    "busca",
                    "%"
                            + f.busca()
                                    .strip()
                                    .replace("!", "!!")
                                    .replace("%", "!%")
                                    .replace("_", "!_") + "%");
        }
        long total = jdbc.sql("select count(*) from cobranca c" + where)
                .params(p)
                .query(Long.class)
                .single();
        List<Cobranca> itens = jdbc.sql(RegistroCobrancas.SELECT + where
                        + " order by c.criada_em desc, c.id desc limit :limite offset :deslocamento")
                .params(p)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query(RegistroCobrancas::cobranca)
                .list();
        Resumo resumo = jdbc.sql("select coalesce(sum(c.valor), 0),"
                        + " coalesce(sum(case when c.situacao in ('PAGA', 'PARCIAL') then c.valor_pago end), 0),"
                        + " coalesce(sum(case when c.situacao in ('AGUARDANDO', 'VENCIDA', 'PROCESSANDO') then c.valor"
                        + " when c.situacao = 'PARCIAL' then c.valor - coalesce(c.valor_pago, 0) end), 0),"
                        + " coalesce(sum(case when c.situacao = 'VENCIDA' then c.valor end), 0)"
                        + " from cobranca c" + where + " and c.situacao not in ('CANCELADA', 'FALHA')")
                .params(p)
                .query((rs, n) ->
                        new Resumo(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBigDecimal(3), rs.getBigDecimal(4)))
                .single();
        return new Pagina(itens, total, resumo);
    }

    @Transactional(readOnly = true)
    public Detalhe detalhe(long id) {
        Cobranca c = registro.exigir(id);
        String fatura = jdbc.sql("select competencia from fatura_concessionaria where id = :id")
                .param("id", c.faturaId())
                .query(String.class)
                .optional()
                .map(comp ->
                        br.com.emconta.faturamento.faturas.Faturas.identificador(c.faturaId(), YearMonth.parse(comp)))
                .orElse(null);
        return new Detalhe(c, fatura, registro.eventos(id));
    }

    /** PDF do boleto, só depois do registro. */
    public byte[] pdf(long id) {
        Cobranca c = registro.exigir(id);
        if (!c.registrada() || c.boletoIdExterno() == null) {
            throw FalhaFaturas.conflito(
                    "COBRANCA_NAO_REGISTRADA", "O boleto ainda não foi registrado na Solução 360.", null);
        }
        try {
            return s360.pdfBoleto(c.boletoIdExterno());
        } catch (FalhaS360 f) {
            throw FalhaFaturas.de(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "S360_INDISPONIVEL",
                    "Não foi possível obter o PDF: " + f.resumo(),
                    null);
        }
    }

    /** UC com fatura vigente na competência (candidata ao lote); classificação vazia impede a emissão. */
    public record UcComFatura(
            long ucId,
            String ucNumero,
            long associadoId,
            String associadoNome,
            long faturaId,
            String classificacaoTarifaria) {}

    /** {@code semClassificacao}: só as UCs sem classificação tarifária. */
    @Transactional(readOnly = true)
    public List<UcComFatura> ucsComFatura(YearMonth competencia, boolean semClassificacao) {
        return jdbc.sql("select u.id, u.numero, a.id, a.nome, f.id, u.classificacao_tarifaria"
                        + " from fatura_concessionaria f"
                        + " join unidade_consumidora u on u.id = f.uc_id join associado a on a.id = f.associado_id"
                        + " where f.vigente and f.competencia = :c"
                        + (semClassificacao ? " and u.classificacao_tarifaria is null" : "")
                        + " order by a.nome, u.numero limit 1000")
                .param("c", competencia.toString())
                .query((rs, n) -> new UcComFatura(
                        rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4), rs.getLong(5), rs.getString(6)))
                .list();
    }

    /** Associado com cobranças vencidas (renegociação). */
    public record Devedor(long associadoId, String nome, long cobrancas, BigDecimal total) {}

    @Transactional(readOnly = true)
    public List<Devedor> devedores(String busca) {
        String filtro = busca == null || busca.strip().length() < 2 ? "" : " and a.nome like :b escape '!'";
        return jdbc.sql("select a.id, a.nome, count(*), sum(c.valor) from cobranca c join associado a on a.id ="
                        + " c.associado_id where c.situacao = 'VENCIDA'" + filtro
                        + " group by a.id, a.nome order by a.nome limit 200")
                .paramSource(
                        filtro.isEmpty()
                                ? Map.of()
                                : Map.of(
                                        "b",
                                        "%"
                                                + busca.strip()
                                                        .replace("!", "!!")
                                                        .replace("%", "!%")
                                                        .replace("_", "!_") + "%"))
                .query((rs, n) -> new Devedor(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getBigDecimal(4)))
                .list();
    }

    @Transactional(readOnly = true)
    public List<Cobranca> vencidas(long associadoId) {
        return jdbc.sql(RegistroCobrancas.SELECT + " where c.associado_id = :a and c.situacao = 'VENCIDA'"
                        + " order by c.vencimento, c.id")
                .param("a", associadoId)
                .query(RegistroCobrancas::cobranca)
                .list();
    }

    /** CSV (separador ";", decimal com vírgula) das cobranças do filtro, até 5.000 linhas. */
    @Transactional(readOnly = true)
    public String csv(Filtro f) {
        Pagina pagina = listar(f, 0, 5000);
        Map<Long, String> nomes = new HashMap<>();
        if (!pagina.itens().isEmpty()) {
            jdbc.sql("select id, nome from associado where id in (:ids)")
                    .param(
                            "ids",
                            pagina.itens().stream()
                                    .map(Cobranca::associadoId)
                                    .distinct()
                                    .toList())
                    .query((rs, n) -> nomes.put(rs.getLong(1), rs.getString(2)))
                    .list();
        }
        StringBuilder csv = new StringBuilder("codigo;associado;competencia;vencimento;valor;recebido;situacao\n");
        for (Cobranca c : pagina.itens()) {
            csv.append(c.codigo())
                    .append(';')
                    .append(celula(nomes.get(c.associadoId())))
                    .append(';')
                    .append(c.competencia())
                    .append(';')
                    .append(c.vencimento())
                    .append(';')
                    .append(decimal(c.valor()))
                    .append(';')
                    .append(decimal(c.pagamento().valorPago()))
                    .append(';')
                    .append(c.situacao())
                    .append('\n');
        }
        return csv.toString();
    }

    private static String decimal(BigDecimal v) {
        return v == null ? "" : v.toPlainString().replace('.', ',');
    }

    /** Aspas e proteção contra fórmula em planilha. */
    private static String celula(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.matches("^[=+\\-@].*") ? "'" + texto : texto;
        return "\"" + t.replace("\"", "\"\"") + "\"";
    }

    /**
     * Origem da tarifa de uma cobrança emitida pela configuração do simulador: classificação, versão e a tarifa da
     * fatura (referência). Vazios nas cobranças anteriores (tarifa da fatura ou informada).
     */
    public record BaseTarifa(String classificacao, Integer versaoConfiguracao, BigDecimal tarifaFaturaKwh) {}

    /**
     * Relatório da diferença de tarifa (decisão de 15/12/2026: só o relatório, nada é cancelado nem reemitido): as
     * cobranças emitidas antes da fonte única (tarifa da fatura ou informada), fora as canceladas, recalculadas com a
     * tarifa sem tributos da configuração vigente na competência de cada uma, para a classificação atual da UC. UC sem
     * classificação ou competência sem configuração vigente fica sem recálculo. CSV com ";" e decimal com vírgula.
     */
    @Transactional(readOnly = true)
    public String csvDiferencaTarifa(
            java.util.function.Function<
                            java.time.YearMonth,
                            java.util.Optional<br.com.emconta.configuracoes.ConfiguracoesSimulador.Versao>>
                    vigenteNaCompetencia) {
        StringBuilder csv = new StringBuilder("codigo;associado;uc;competencia;situacao;kwh;tarifa_usada;origem;"
                + "classificacao_uc;tarifa_simulador;versao_simulador;desconto_percentual;valor_emitido;"
                + "valor_pela_tarifa_do_simulador;diferenca\n");
        jdbc.sql("select c.codigo, a.nome, u.numero, c.competencia, c.situacao, c.energia_kwh, c.tarifa_kwh,"
                        + " c.tarifa_origem, u.classificacao_tarifaria, c.desconto_percentual, c.valor"
                        + " from cobranca c join associado a on a.id = c.associado_id"
                        + " join unidade_consumidora u on u.id = c.uc_id"
                        + " where c.tarifa_origem in ('FATURA', 'INFORMADA') and c.situacao <> 'CANCELADA'"
                        + " order by c.competencia, c.id limit 5000")
                .query(rs -> {
                    String classificacao = rs.getString(9);
                    var vigente = vigenteNaCompetencia
                            .apply(java.time.YearMonth.parse(rs.getString(4)))
                            .orElse(null);
                    BigDecimal tarifa = classificacao == null || vigente == null
                            ? null
                            : BigDecimal.valueOf(vigente.configuracao()
                                    .tarifaBaixaTensao(
                                            br.com.emconta.configuracoes.ClassificacaoTarifaria.valueOf(classificacao))
                                    .semImposto());
                    BigDecimal energia = rs.getBigDecimal(6);
                    BigDecimal desconto = rs.getBigDecimal(10);
                    BigDecimal valor = rs.getBigDecimal(11);
                    BigDecimal recalculado = tarifa == null
                            ? null
                            : energia.multiply(tarifa)
                                    .multiply(BigDecimal.valueOf(100).subtract(desconto))
                                    .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
                    csv.append(rs.getString(1))
                            .append(';')
                            .append(celula(rs.getString(2)))
                            .append(';')
                            .append(celula(rs.getString(3)))
                            .append(';')
                            .append(rs.getString(4))
                            .append(';')
                            .append(rs.getString(5))
                            .append(';')
                            .append(decimal(energia))
                            .append(';')
                            .append(decimal(rs.getBigDecimal(7)))
                            .append(';')
                            .append(rs.getString(8))
                            .append(';')
                            .append(classificacao == null ? "sem classificação" : classificacao)
                            .append(';')
                            .append(decimal(tarifa))
                            .append(';')
                            .append(tarifa == null ? "" : String.valueOf(vigente.numero()))
                            .append(';')
                            .append(decimal(desconto))
                            .append(';')
                            .append(decimal(valor))
                            .append(';')
                            .append(decimal(recalculado))
                            .append(';')
                            .append(decimal(recalculado == null ? null : recalculado.subtract(valor)))
                            .append('\n');
                });
        return csv.toString();
    }

    public BaseTarifa baseTarifa(long id) {
        return jdbc.sql("select classificacao_tarifaria, configuracao_simulador_versao, tarifa_fatura_kwh from cobranca"
                        + " where id = :id")
                .param("id", id)
                .query((rs, n) ->
                        new BaseTarifa(rs.getString(1), (Integer) rs.getObject(2, Integer.class), rs.getBigDecimal(3)))
                .optional()
                .orElse(new BaseTarifa(null, null, null));
    }
}

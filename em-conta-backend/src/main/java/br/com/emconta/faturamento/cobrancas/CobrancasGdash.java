package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.faturamento.CobrancasHistoricasGdash;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cobranças históricas do GDASH (importadas, somente leitura). O financeiro acompanha as que ficaram em aberto até
 * migrarem para a Solução 360: a reimportação da planilha atualiza a situação pelo id do GDASH e a baixa manual
 * registra um pagamento recebido fora do GDASH (prevalece sobre a reimportação). Nada aqui chama a Solução 360, envia
 * mensagem ou gera comissão.
 */
@Service
public class CobrancasGdash implements CobrancasHistoricasGdash {

    public static final int TAMANHO_MAXIMO = 100;

    private final JdbcClient jdbc;
    private final Clock clock;

    CobrancasGdash(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record BaixaManual(LocalDate data, BigDecimal valor, String observacao, Long autorId) {}

    public record Cobranca(
            long id,
            String gdashId,
            long associadoId,
            String associadoNome,
            Long ucId,
            String ucNumero,
            YearMonth competencia,
            LocalDate vencimento,
            LocalDate pagamento,
            Situacao situacao,
            String situacaoGdash,
            String codigoBarras,
            BigDecimal valorTotal,
            BigDecimal valorPago,
            BigDecimal multasJuros,
            BigDecimal desconto,
            BigDecimal valorFaturaConcessionaria,
            BigDecimal outrosValoresSpe,
            BigDecimal consumoCompensadoKwh,
            String usinaNome,
            Long usinaId,
            String url,
            BaixaManual baixaManual,
            Instant importadaEm,
            Instant atualizadaEm,
            long versao) {}

    public record Evento(String tipo, String detalhe, Long autorId, Instant ocorridoEm) {}

    public record Detalhe(Cobranca cobranca, List<Evento> eventos) {}

    public record Filtro(
            Long associadoId,
            List<Situacao> situacoes,
            YearMonth competencia,
            Long instituicaoId,
            String busca,
            Boolean comBaixaManual) {}

    public record Resumo(BigDecimal total, BigDecimal pago, BigDecimal aberto, BigDecimal vencido) {}

    public record Pagina(List<Cobranca> itens, long total, Resumo resumo) {}

    private static final String SELECT = "select g.*, a.nome associado_nome, u.numero uc_numero from cobranca_gdash g"
            + " join associado a on a.id = g.associado_id left join unidade_consumidora u on u.id = g.uc_id";

    // ------------------------------------------------------------------ consulta

    @Transactional(readOnly = true)
    public Pagina listar(Filtro f, int pagina, int tamanho) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> p = new HashMap<>();
        if (f.associadoId() != null) {
            where.append(" and g.associado_id = :a");
            p.put("a", f.associadoId());
        }
        if (f.situacoes() != null && !f.situacoes().isEmpty()) {
            where.append(" and g.situacao in (:s)");
            p.put("s", f.situacoes().stream().map(Enum::name).toList());
        }
        if (f.competencia() != null) {
            where.append(" and g.competencia = :c");
            p.put("c", f.competencia().toString());
        }
        if (f.instituicaoId() != null) {
            where.append(" and a.instituicao_id = :i");
            p.put("i", f.instituicaoId());
        }
        if (f.comBaixaManual() != null) {
            where.append(f.comBaixaManual() ? " and g.baixa_manual_em is not null" : " and g.baixa_manual_em is null");
        }
        String busca = f.busca() == null ? "" : f.busca().strip();
        if (busca.length() >= 2) {
            where.append(" and (a.nome like :b escape '!' or u.numero like :b escape '!')");
            p.put("b", "%" + busca.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        String de = " from cobranca_gdash g join associado a on a.id = g.associado_id left join unidade_consumidora u"
                + " on u.id = g.uc_id" + where;
        long total =
                jdbc.sql("select count(*)" + de).params(p).query(Long.class).single();
        Resumo resumo = jdbc.sql("select coalesce(sum(g.valor_total), 0), coalesce(sum(case when g.situacao = 'PAGA'"
                        + " then coalesce(g.baixa_manual_valor, g.valor_pago, 0) end), 0), coalesce(sum(case when"
                        + " g.situacao <> 'PAGA' then g.valor_total end), 0), coalesce(sum(case when g.situacao ="
                        + " 'VENCIDA' then g.valor_total end), 0)" + de)
                .params(p)
                .query((rs, n) ->
                        new Resumo(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBigDecimal(3), rs.getBigDecimal(4)))
                .single();
        List<Cobranca> itens = jdbc.sql(SELECT + where
                        + " order by g.competencia desc, a.nome, g.id limit :limite offset :deslocamento")
                .params(p)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query(CobrancasGdash::cobranca)
                .list();
        return new Pagina(itens, total, resumo);
    }

    @Transactional(readOnly = true)
    public Detalhe detalhe(long id) {
        Cobranca c = jdbc.sql(SELECT + " where g.id = :id")
                .param("id", id)
                .query(CobrancasGdash::cobranca)
                .optional()
                .orElseThrow(CobrancasGdash::naoEncontrada);
        List<Evento> eventos = jdbc.sql("select tipo, detalhe, autor_usuario_id, ocorrido_em from cobranca_gdash_evento"
                        + " where cobranca_gdash_id = :id order by ocorrido_em desc, id desc")
                .param("id", id)
                .query((rs, n) -> new Evento(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getObject(3, Long.class),
                        rs.getTimestamp(4).toInstant()))
                .list();
        return new Detalhe(c, eventos);
    }

    /** CSV (;) do filtro, sem documento nem contato; texto que começa com = + - @ é neutralizado. */
    @Transactional(readOnly = true)
    public String csv(Filtro f) {
        StringBuilder csv = new StringBuilder(
                "id_gdash;associado;uc;competencia;vencimento;pagamento;situacao;valor_total;valor_pago;multas_juros;"
                        + "desconto;baixa_manual_em;baixa_manual_valor\n");
        for (Cobranca c : listar(f, 0, 100_000).itens()) {
            csv.append(celula(c.gdashId()))
                    .append(';')
                    .append(celula(c.associadoNome()))
                    .append(';')
                    .append(celula(c.ucNumero()))
                    .append(';')
                    .append(c.competencia() == null ? "" : c.competencia())
                    .append(';')
                    .append(c.vencimento() == null ? "" : c.vencimento())
                    .append(';')
                    .append(c.pagamento() == null ? "" : c.pagamento())
                    .append(';')
                    .append(c.situacao())
                    .append(';')
                    .append(decimal(c.valorTotal()))
                    .append(';')
                    .append(decimal(c.valorPago()))
                    .append(';')
                    .append(decimal(c.multasJuros()))
                    .append(';')
                    .append(decimal(c.desconto()))
                    .append(';')
                    .append(c.baixaManual() == null ? "" : c.baixaManual().data())
                    .append(';')
                    .append(
                            c.baixaManual() == null
                                    ? ""
                                    : decimal(c.baixaManual().valor()))
                    .append('\n');
        }
        return csv.toString();
    }

    // ------------------------------------------------------------------ baixa manual

    /**
     * Pagamento recebido fora do GDASH (transferência, acordo): a cobrança fica PAGA com data, valor e observação, e a
     * baixa prevalece sobre reimportações. Só para cobrança ainda não paga.
     */
    @Transactional
    public void registrarBaixaManual(
            long autor, long id, long versao, LocalDate data, BigDecimal valor, String observacao) {
        Map<String, Object> atual = jdbc
                .sql("select situacao, versao from cobranca_gdash where id = :id for update")
                .param("id", id)
                .query()
                .listOfRows()
                .stream()
                .findFirst()
                .orElseThrow(CobrancasGdash::naoEncontrada);
        if (((Number) atual.get("versao")).longValue() != versao) {
            throw FalhaFaturas.conflito("CONFLITO_CONCORRENTE", "A cobrança mudou. Recarregue e tente de novo.", null);
        }
        if ("PAGA".equals(atual.get("situacao"))) {
            throw FalhaFaturas.conflito("COBRANCA_JA_PAGA", "A cobrança já está paga.", null);
        }
        Map<String, String> erros = new HashMap<>();
        if (data == null || data.isAfter(LocalDate.now(clock))) {
            erros.put("data", "Informe a data do pagamento (não futura).");
        }
        if (valor == null || valor.signum() <= 0 || valor.scale() > 2) {
            erros.put("valor", "Informe o valor pago (maior que zero, até duas casas decimais).");
        }
        String obs = observacao == null ? "" : observacao.strip();
        if (obs.length() < 3 || obs.length() > 300) {
            erros.put("observacao", "Descreva como foi pago (3 a 300 caracteres).");
        }
        if (!erros.isEmpty()) {
            throw FalhaFaturas.camposInvalidos(erros);
        }
        Instant agora = clock.instant();
        jdbc.sql("update cobranca_gdash set situacao = 'PAGA', baixa_manual_em = :d, baixa_manual_valor = :v,"
                        + " baixa_manual_observacao = :o, baixa_manual_por = :autor, atualizada_em = :agora,"
                        + " versao = versao + 1 where id = :id")
                .param("d", data)
                .param("v", valor)
                .param("o", obs)
                .param("autor", autor)
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .update();
        evento(id, "BAIXA_MANUAL", "Pago em " + data + " · R$ " + valor.toPlainString() + " · " + obs, autor, agora);
    }

    // ------------------------------------------------------------------ importação

    @Override
    @Transactional
    public Gravacao gravar(long autor, Historica h) {
        Instant agora = clock.instant();
        Map<String, Object> atual = jdbc
                .sql("select * from cobranca_gdash where gdash_id = :g for update")
                .param("g", h.gdashId())
                .query()
                .listOfRows()
                .stream()
                .findFirst()
                .orElse(null);
        if (atual == null) {
            GeneratedKeyHolder chave = new GeneratedKeyHolder();
            jdbc.sql("insert into cobranca_gdash (gdash_id, gdash_cliente_id, associado_id, uc_id, competencia,"
                            + " vencimento, pagamento, situacao, situacao_gdash, codigo_barras, valor_total, valor_pago,"
                            + " multas_juros, desconto, valor_fatura_concessionaria, outros_valores_spe,"
                            + " consumo_compensado_kwh, usina_nome, usina_id, empresa, transacao_id, url, criada_gdash_em,"
                            + " atualizada_gdash_em, importada_em, atualizada_em) values (:gdash, :cliente, :associado,"
                            + " :uc, :competencia, :vencimento, :pagamento, :situacao, :situacaoGdash, :barras, :total,"
                            + " :pago, :multas, :desconto, :fatura, :outros, :consumo, :usinaNome, :usina, :empresa,"
                            + " :transacao, :url, :criada, :atualizadaGdash, :agora, :agora)")
                    .params(parametros(h))
                    .param("situacao", h.situacao().name())
                    .param("agora", Timestamp.from(agora))
                    .update(chave);
            long id = chave.getKey().longValue();
            evento(id, "IMPORTADA", "Importada do GDASH (" + h.situacaoGdash() + ")", autor, agora);
            return new Gravacao(Acao.CRIADA, id, false, List.of());
        }
        long id = ((Number) atual.get("id")).longValue();
        boolean baixaManual = atual.get("baixa_manual_em") != null;
        boolean conflito = baixaManual && h.situacao() != Situacao.PAGA;
        // A baixa manual prevalece: a situação continua PAGA mesmo que a planilha diga o contrário.
        String situacao = baixaManual ? Situacao.PAGA.name() : h.situacao().name();
        Map<String, Object> novos = parametros(h);
        novos.put("situacao", situacao);
        if (!mudou(atual, novos)) {
            return new Gravacao(Acao.SEM_MUDANCA, id, conflito, List.of());
        }
        List<Mudanca> mudancas = mudancas(atual, novos);
        String antes = (String) atual.get("situacao");
        jdbc.sql("update cobranca_gdash set gdash_cliente_id = :cliente, associado_id = :associado, uc_id = :uc,"
                        + " competencia = :competencia, vencimento = :vencimento, pagamento = :pagamento,"
                        + " situacao = :situacao, situacao_gdash = :situacaoGdash, codigo_barras = :barras,"
                        + " valor_total = :total, valor_pago = :pago, multas_juros = :multas, desconto = :desconto,"
                        + " valor_fatura_concessionaria = :fatura, outros_valores_spe = :outros,"
                        + " consumo_compensado_kwh = :consumo, usina_nome = :usinaNome, usina_id = :usina,"
                        + " empresa = :empresa, transacao_id = :transacao, url = :url, criada_gdash_em = :criada,"
                        + " atualizada_gdash_em = :atualizadaGdash, atualizada_em = :agora, versao = versao + 1"
                        + " where id = :id")
                .params(novos)
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .update();
        evento(
                id,
                "ATUALIZADA",
                Objects.equals(antes, situacao)
                        ? "Reimportação do GDASH: dados atualizados"
                        : "Reimportação do GDASH: " + antes + " → " + situacao,
                autor,
                agora);
        // Valor anterior e novo de cada campo acompanhado, com a data da importação.
        for (Mudanca m : mudancas) {
            jdbc.sql(
                            "insert into cobranca_gdash_evento (cobranca_gdash_id, tipo, detalhe, autor_usuario_id, ocorrido_em,"
                                    + " campo, valor_anterior, valor_novo) values (:id, 'ALTERACAO_IMPORTADA', :detalhe, :autor,"
                                    + " :agora, :campo, :antes, :depois)")
                    .param("id", id)
                    .param("detalhe", limitar(m.descricao(), 500))
                    .param("autor", autor)
                    .param("agora", Timestamp.from(agora))
                    .param("campo", m.campo().name())
                    .param("antes", limitar(m.anterior(), 40))
                    .param("depois", limitar(m.novo(), 40))
                    .update();
        }
        return new Gravacao(Acao.ATUALIZADA, id, conflito, mudancas);
    }

    /** Vencimento, valor total, valor pago e situação que a reimportação muda (mesma comparação do update). */
    private static List<Mudanca> mudancas(Map<String, Object> atual, Map<String, Object> novos) {
        List<Mudanca> lista = new java.util.ArrayList<>();
        Map<Campo, String[]> campos = new java.util.LinkedHashMap<>();
        campos.put(Campo.VENCIMENTO, new String[] {"vencimento", "vencimento"});
        campos.put(Campo.VALOR_TOTAL, new String[] {"total", "valor_total"});
        campos.put(Campo.VALOR_PAGO, new String[] {"pago", "valor_pago"});
        campos.put(Campo.SITUACAO, new String[] {"situacao", "situacao"});
        campos.forEach((campo, chaves) -> {
            Object novo = novos.get(chaves[0]);
            Object gravado = atual.get(chaves[1]);
            if (!igual(novo, gravado)) {
                lista.add(new Mudanca(campo, texto(gravado), texto(novo)));
            }
        });
        return lista;
    }

    private static String texto(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof BigDecimal b) {
            return b.toPlainString();
        }
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        return v.toString();
    }

    private static Map<String, Object> parametros(Historica h) {
        Map<String, Object> p = new HashMap<>();
        p.put("gdash", h.gdashId());
        p.put("cliente", h.gdashClienteId());
        p.put("associado", h.associadoId());
        p.put("uc", h.ucId());
        p.put("competencia", h.competencia() == null ? null : h.competencia().toString());
        p.put("vencimento", h.vencimento());
        p.put("pagamento", h.pagamento());
        p.put("situacaoGdash", limitar(h.situacaoGdash(), 40));
        p.put("barras", limitar(h.codigoBarras(), 80));
        p.put("total", h.valorTotal());
        p.put("pago", h.valorPago());
        p.put("multas", h.multasJuros());
        p.put("desconto", h.desconto());
        p.put("fatura", h.valorFaturaConcessionaria());
        p.put("outros", h.outrosValoresSpe());
        p.put("consumo", h.consumoCompensadoKwh());
        p.put("usinaNome", limitar(h.usinaNome(), 150));
        p.put("usina", h.usinaId());
        p.put("empresa", limitar(h.empresa(), 150));
        p.put("transacao", limitar(h.transacaoId(), 60));
        p.put("url", limitar(h.url(), 500));
        p.put("criada", h.criadaGdashEm() == null ? null : Timestamp.from(h.criadaGdashEm()));
        p.put("atualizadaGdash", h.atualizadaGdashEm() == null ? null : Timestamp.from(h.atualizadaGdashEm()));
        return p;
    }

    /** Compara o que a reimportação traria com o que está gravado (mesmas colunas do update). */
    private static boolean mudou(Map<String, Object> atual, Map<String, Object> novos) {
        Map<String, String> colunas = Map.ofEntries(
                Map.entry("cliente", "gdash_cliente_id"),
                Map.entry("associado", "associado_id"),
                Map.entry("uc", "uc_id"),
                Map.entry("competencia", "competencia"),
                Map.entry("vencimento", "vencimento"),
                Map.entry("pagamento", "pagamento"),
                Map.entry("situacao", "situacao"),
                Map.entry("situacaoGdash", "situacao_gdash"),
                Map.entry("barras", "codigo_barras"),
                Map.entry("total", "valor_total"),
                Map.entry("pago", "valor_pago"),
                Map.entry("multas", "multas_juros"),
                Map.entry("desconto", "desconto"),
                Map.entry("fatura", "valor_fatura_concessionaria"),
                Map.entry("outros", "outros_valores_spe"),
                Map.entry("consumo", "consumo_compensado_kwh"),
                Map.entry("usinaNome", "usina_nome"),
                Map.entry("usina", "usina_id"),
                Map.entry("empresa", "empresa"),
                Map.entry("transacao", "transacao_id"),
                Map.entry("url", "url"),
                Map.entry("criada", "criada_gdash_em"),
                Map.entry("atualizadaGdash", "atualizada_gdash_em"));
        for (var e : colunas.entrySet()) {
            if (!igual(novos.get(e.getKey()), atual.get(e.getValue()))) {
                return true;
            }
        }
        return false;
    }

    private static boolean igual(Object novo, Object gravado) {
        if (novo == null || gravado == null) {
            return novo == null && gravado == null;
        }
        if (novo instanceof BigDecimal a && gravado instanceof BigDecimal b) {
            return a.compareTo(b) == 0;
        }
        if (novo instanceof Number a && gravado instanceof Number b) {
            return a.longValue() == b.longValue();
        }
        if (novo instanceof LocalDate d) {
            return gravado instanceof java.sql.Date g ? g.toLocalDate().equals(d) : d.equals(gravado);
        }
        if (novo instanceof Timestamp t) {
            Instant gravadoInstante = gravado instanceof Timestamp g
                    ? g.toInstant()
                    : gravado instanceof java.time.LocalDateTime l ? l.toInstant(java.time.ZoneOffset.UTC) : null;
            return t.toInstant().equals(gravadoInstante);
        }
        return novo.toString().equals(gravado.toString());
    }

    private static String limitar(String texto, int maximo) {
        return texto == null || texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    // ------------------------------------------------------------------ apoio

    private void evento(long id, String tipo, String detalhe, Long autor, Instant agora) {
        jdbc.sql("insert into cobranca_gdash_evento (cobranca_gdash_id, tipo, detalhe, autor_usuario_id, ocorrido_em)"
                        + " values (:id, :tipo, :detalhe, :autor, :agora)")
                .param("id", id)
                .param("tipo", tipo)
                .param("detalhe", limitar(detalhe, 500))
                .param("autor", autor)
                .param("agora", Timestamp.from(agora))
                .update();
    }

    private static Cobranca cobranca(ResultSet rs, int n) throws SQLException {
        String competencia = rs.getString("competencia");
        java.sql.Date baixa = rs.getDate("baixa_manual_em");
        return new Cobranca(
                rs.getLong("id"),
                rs.getString("gdash_id"),
                rs.getLong("associado_id"),
                rs.getString("associado_nome"),
                rs.getObject("uc_id", Long.class),
                rs.getString("uc_numero"),
                competencia == null ? null : YearMonth.parse(competencia),
                data(rs.getDate("vencimento")),
                data(rs.getDate("pagamento")),
                Situacao.valueOf(rs.getString("situacao")),
                rs.getString("situacao_gdash"),
                rs.getString("codigo_barras"),
                rs.getBigDecimal("valor_total"),
                rs.getBigDecimal("valor_pago"),
                rs.getBigDecimal("multas_juros"),
                rs.getBigDecimal("desconto"),
                rs.getBigDecimal("valor_fatura_concessionaria"),
                rs.getBigDecimal("outros_valores_spe"),
                rs.getBigDecimal("consumo_compensado_kwh"),
                rs.getString("usina_nome"),
                rs.getObject("usina_id", Long.class),
                rs.getString("url"),
                baixa == null
                        ? null
                        : new BaixaManual(
                                baixa.toLocalDate(),
                                rs.getBigDecimal("baixa_manual_valor"),
                                rs.getString("baixa_manual_observacao"),
                                rs.getObject("baixa_manual_por", Long.class)),
                rs.getTimestamp("importada_em").toInstant(),
                rs.getTimestamp("atualizada_em").toInstant(),
                rs.getLong("versao"));
    }

    private static LocalDate data(java.sql.Date d) {
        return d == null ? null : d.toLocalDate();
    }

    private static String decimal(BigDecimal v) {
        return v == null ? "" : v.toPlainString().replace('.', ',');
    }

    private static String celula(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.matches("^[=+\\-@].*") ? "'" + texto : texto;
        return t.contains(";") || t.contains("\"") || t.contains("\n") ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }

    static FalhaFaturas naoEncontrada() {
        return FalhaFaturas.naoEncontrado("COBRANCA_GDASH_NAO_ENCONTRADA", "Cobrança do GDASH não encontrada.");
    }
}

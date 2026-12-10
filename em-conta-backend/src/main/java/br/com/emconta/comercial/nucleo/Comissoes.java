package br.com.emconta.comercial.nucleo;

import br.com.emconta.associados.PendenciasAssociados;
import br.com.emconta.configuracoes.ParametroSistema;
import br.com.emconta.configuracoes.ParametrosSistema;
import br.com.emconta.faturamento.CobrancaPaga;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Comissões dos vendedores (M13; respostas do responsável de 09/12/2026). Base: o principal pago (sem juros, multa e
 * acréscimos) da primeira cobrança paga do associado; percentual: o parâmetro {@code COMISSAO_PERCENTUAL}, vazio até
 * ser preenchido; vendedor: o do cadastro do associado, gravado quando a comissão nasce.
 *
 * <p>Uma comissão por associado, garantida pelo banco: a sincronização é idempotente e pode rodar pelo evento de
 * pagamento, pela rotina periódica ou pelo reprocessamento manual quantas vezes for.
 *
 * <ul>
 *   <li>PREVISTA: primeira cobrança emitida com valor > 0 (não cancelada, renegociada nem com falha). Sem vendedor,
 *       não nasce e abre a pendência "sem vendedor". Se a cobrança dela for cancelada, renegociada ou falhar antes do
 *       pagamento, é DESCARTADA (sai das listas, fica no histórico) e outra cobrança pode originar a prevista.
 *   <li>APURADA: a primeira cobrança paga com principal > 0 foi baixada; grava base, percentual e valor, no mês da
 *       baixa (ou no primeiro mês aberto, se aquele já fechou). Sem percentual, fica prevista e aguardando.
 *   <li>Pagamento-base desfeito: APURADA vira ESTORNADA; APROVADA ou PAGA ganham um AJUSTE negativo no mês aberto
 *       seguinte, ligado à original (o mês fechado não muda).
 * </ul>
 */
@Service
public class Comissoes {

    private static final Logger log = LoggerFactory.getLogger(Comissoes.class);

    public enum Situacao {
        PREVISTA,
        APURADA,
        APROVADA,
        PAGA,
        ESTORNADA,
        DESCARTADA
    }

    public record Comissao(
            long id,
            String tipo,
            long associadoId,
            String associadoNome,
            long vendedorId,
            long cobrancaId,
            String cobrancaCodigo,
            Long comissaoOrigemId,
            Situacao situacao,
            YearMonth competencia,
            BigDecimal baseValor,
            Integer percentual,
            BigDecimal valor,
            String motivo,
            Instant aprovadaEm,
            Long aprovadaPor,
            LocalDate pagaEm,
            String pagamentoReferencia,
            Instant criadaEm,
            long versao) {}

    public record Evento(String tipo, String detalhe, Long autorId, Instant ocorridoEm) {}

    public record ResumoVendedor(long vendedorId, long associados, BigDecimal recebido, BigDecimal comissao) {}

    public record Aprovacao(int aprovadas, int aguardandoOutroAprovador, boolean mesFechado) {}

    private static final Set<String> SEM_EFEITO = Set.of("CANCELADA", "RENEGOCIADA", "FALHA");

    static final String PRIMEIRA_NO_GDASH =
            "A primeira fatura paga do cliente foi no GDASH: o cliente não gera comissão.";

    private final JdbcClient jdbc;
    private final ParametrosSistema parametros;
    private final PendenciasAssociados pendencias;
    private final MetasComerciais metas;
    private final Clock clock;
    private final TransactionTemplate transacao;
    private final ZoneId fuso = ZoneId.of("America/Campo_Grande");

    Comissoes(
            JdbcClient jdbc,
            ParametrosSistema parametros,
            PendenciasAssociados pendencias,
            MetasComerciais metas,
            Clock clock,
            PlatformTransactionManager transacoes) {
        this.jdbc = jdbc;
        this.parametros = parametros;
        this.pendencias = pendencias;
        this.metas = metas;
        this.clock = clock;
        this.transacao = new TransactionTemplate(transacoes);
    }

    // ------------------------------------------------------------------ sincronização (idempotente)

    @ApplicationModuleListener
    void cobrancaPaga(CobrancaPaga evento) {
        sincronizar(evento.associadoId());
    }

    /** Rotina periódica: novas emissões, cancelamentos e pagamentos desfeitos que não chegam por evento. */
    @Scheduled(initialDelayString = "PT4M", fixedDelayString = "${emconta.comissoes.sincronizacao-intervalo:PT15M}")
    void sincronizarPeriodicamente() {
        try {
            sincronizarTodos();
        } catch (RuntimeException e) {
            log.warn(
                    "Comissões: falha na sincronização periódica ({})",
                    e.getClass().getSimpleName());
        }
    }

    /** Todos os associados com cobrança. @return quantos foram conferidos */
    public int sincronizarTodos() {
        List<Long> associados = jdbc.sql("select distinct associado_id from cobranca order by associado_id")
                .query(Long.class)
                .list();
        associados.forEach(this::sincronizar);
        return associados.size();
    }

    /** Confere e atualiza a comissão do associado, numa transação que trava o associado (serializa concorrentes). */
    public void sincronizar(long associado) {
        transacao.executeWithoutResult(status -> sincronizarNaTransacao(associado, 0));
    }

    private void sincronizarNaTransacao(long associado, int profundidade) {
        jdbc.sql("select id from associado where id = :a for update")
                .param("a", associado)
                .query(Long.class)
                .optional();
        Optional<Map<String, Object>> atual = jdbc
                .sql("select id, situacao, cobranca_id, vendedor_id, base_valor,"
                        + " percentual, valor from comissao where associado_id = :a and tipo = 'NORMAL'"
                        + " and situacao <> 'DESCARTADA' for update")
                .param("a", associado)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
        Instant agora = clock.instant();
        if (atual.isEmpty()) {
            criarPrevista(associado, agora);
            return;
        }
        Map<String, Object> c = atual.get();
        long id = ((Number) c.get("id")).longValue();
        Situacao situacao = Situacao.valueOf((String) c.get("situacao"));
        long cobranca = ((Number) c.get("cobranca_id")).longValue();
        String situacaoCobranca = situacaoCobranca(cobranca);
        switch (situacao) {
            case PREVISTA -> {
                Optional<Map<String, Object>> paga = primeiraPaga(associado);
                if (primeiraPagaNoGdash(associado)) {
                    // A cobrança histórica do GDASH chegou depois da prevista: a primeira fatura paga foi no GDASH.
                    jdbc.sql("update comissao set situacao = 'DESCARTADA', motivo = :m, atualizada_em = :agora,"
                                    + " versao = versao + 1 where id = :id")
                            .param("m", PRIMEIRA_NO_GDASH)
                            .param("agora", Timestamp.from(agora))
                            .param("id", id)
                            .update();
                    evento(id, "DESCARTADA", PRIMEIRA_NO_GDASH, null, agora);
                } else if (paga.isPresent()) {
                    apurar(id, cobranca, paga.get(), agora);
                } else if (SEM_EFEITO.contains(situacaoCobranca)) {
                    jdbc.sql("update comissao set situacao = 'DESCARTADA', motivo = :m, atualizada_em = :agora,"
                                    + " versao = versao + 1 where id = :id")
                            .param("m", "A cobrança de origem ficou " + situacaoCobranca.toLowerCase() + ".")
                            .param("agora", Timestamp.from(agora))
                            .param("id", id)
                            .update();
                    evento(id, "DESCARTADA", "Cobrança de origem " + situacaoCobranca.toLowerCase(), null, agora);
                    if (profundidade == 0) {
                        sincronizarNaTransacao(associado, 1); // outra cobrança pode originar a prevista
                    }
                }
            }
            case APURADA -> {
                if (!"PAGA".equals(situacaoCobranca)) {
                    estornarApurada(
                            id, "Pagamento-base desfeito: a cobrança está " + situacaoCobranca + ".", null, agora);
                }
            }
            case APROVADA, PAGA -> {
                if (!"PAGA".equals(situacaoCobranca)) {
                    lancarAjuste(id, "Pagamento-base desfeito: a cobrança está " + situacaoCobranca + ".", null, agora);
                }
            }
            default -> {
                // ESTORNADA: a comissão do associado já existiu; não nasce outra.
            }
        }
    }

    private void criarPrevista(long associado, Instant agora) {
        Optional<Long> cobranca = jdbc.sql(
                        "select id from cobranca where associado_id = :a and valor > 0"
                                + " and situacao in ('AGUARDANDO', 'VENCIDA', 'PARCIAL', 'PAGA') order by criada_em, id limit 1")
                .param("a", associado)
                .query(Long.class)
                .optional();
        if (cobranca.isEmpty() || primeiraPagaNoGdash(associado)) {
            return;
        }
        Optional<Long> vendedor = jdbc.sql("select usuario_id from associado_equipe where associado_id = :a"
                        + " and papel = 'VENDEDOR' limit 1")
                .param("a", associado)
                .query(Long.class)
                .optional();
        if (vendedor.isEmpty()) {
            pendencias.semVendedor(associado);
            return;
        }
        try {
            jdbc.sql("insert into comissao (tipo, associado_id, vendedor_id, cobranca_id, situacao, criada_em,"
                            + " atualizada_em) values ('NORMAL', :a, :v, :c, 'PREVISTA', :agora, :agora)")
                    .param("a", associado)
                    .param("v", vendedor.get())
                    .param("c", cobranca.get())
                    .param("agora", Timestamp.from(agora))
                    .update();
        } catch (DuplicateKeyException e) {
            return; // outra transação criou ao mesmo tempo: uma por associado
        }
        long id = jdbc.sql(
                        "select id from comissao where associado_id = :a and tipo = 'NORMAL' and situacao = 'PREVISTA'")
                .param("a", associado)
                .query(Long.class)
                .single();
        evento(id, "PREVISTA", "Primeira cobrança emitida", null, agora);
        pendencias.vendedorInformado(associado);
        Optional<Map<String, Object>> paga = primeiraPaga(associado);
        if (paga.isPresent()) {
            apurar(id, cobranca.get(), paga.get(), agora);
        }
    }

    private void apurar(long id, long cobrancaPrevista, Map<String, Object> paga, Instant agora) {
        Optional<Integer> percentual = parametros.valor(ParametroSistema.COMISSAO_PERCENTUAL);
        long cobranca = ((Number) paga.get("id")).longValue();
        if (cobranca != cobrancaPrevista) {
            jdbc.sql("update comissao set cobranca_id = :c, atualizada_em = :agora where id = :id")
                    .param("c", cobranca)
                    .param("agora", Timestamp.from(agora))
                    .param("id", id)
                    .update();
            evento(
                    id,
                    "COBRANCA_TROCADA",
                    "Primeira cobrança paga: "
                            + IndicadoresComerciais.referenciaCobranca((String) paga.get("codigo"), cobranca),
                    null,
                    agora);
        }
        if (percentual.isEmpty()) {
            jdbc.sql("update comissao set motivo = :m where id = :id and coalesce(motivo, '') <> :m")
                    .param("m", MOTIVO_SEM_PERCENTUAL)
                    .param("id", id)
                    .update();
            return;
        }
        BigDecimal base = ((BigDecimal) paga.get("principal")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal valor = base.multiply(BigDecimal.valueOf(percentual.get()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        LocalDate baixa = ((java.sql.Date) paga.get("data_baixa")).toLocalDate();
        YearMonth competencia = metas.primeiroAberto(YearMonth.from(baixa));
        jdbc.sql("update comissao set situacao = 'APURADA', competencia = :comp, base_valor = :base, percentual = :p,"
                        + " valor = :v, motivo = null, atualizada_em = :agora, versao = versao + 1 where id = :id")
                .param("comp", competencia.toString())
                .param("base", base)
                .param("p", percentual.get())
                .param("v", valor)
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .update();
        evento(id, "APURADA", percentual.get() + "% sobre " + base + " (baixa em " + baixa + ")", null, agora);
    }

    static final String MOTIVO_SEM_PERCENTUAL =
            "Aguardando o percentual da comissão (parâmetro COMISSAO_PERCENTUAL sem valor).";

    private Optional<Map<String, Object>> primeiraPaga(long associado) {
        return jdbc
                .sql("select c.id, c.codigo, c.data_baixa, "
                        + IndicadoresComerciais.PRINCIPAL
                        + " principal from cobranca c where c.associado_id = :a"
                        + " and c.situacao = 'PAGA' and c.data_baixa is not null and "
                        + IndicadoresComerciais.PRINCIPAL
                        + " > 0 order by c.data_baixa, c.id limit 1")
                .param("a", associado)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
    }

    /**
     * A comissão é paga só sobre a primeira fatura paga do cliente, pela data de pagamento (resposta de 10/12/2026). Se
     * ela foi uma cobrança histórica do GDASH (paga antes ou no mesmo dia da primeira paga da Em Conta), o cliente nunca
     * gera comissão. As cobranças do GDASH em si nunca geram comissão nem contam como "primeira cobrança paga".
     */
    boolean primeiraPagaNoGdash(long associado) {
        Optional<LocalDate> gdash = jdbc.sql("select coalesce(baixa_manual_em, pagamento) from cobranca_gdash"
                        + " where associado_id = :a and situacao = 'PAGA' and coalesce(baixa_manual_em, pagamento)"
                        + " is not null order by 1 limit 1")
                .param("a", associado)
                .query((rs, n) -> rs.getObject(1, LocalDate.class))
                .optional();
        if (gdash.isEmpty()) {
            // Paga no GDASH sem data de pagamento: é histórico, anterior a qualquer cobrança da Em Conta.
            return jdbc.sql("select count(*) from cobranca_gdash where associado_id = :a and situacao = 'PAGA'")
                            .param("a", associado)
                            .query(Long.class)
                            .single()
                    > 0;
        }
        Optional<LocalDate> emConta = primeiraPaga(associado).map(p -> {
            Object data = p.get("data_baixa");
            return data instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) data;
        });
        return emConta.isEmpty() || !gdash.get().isAfter(emConta.get());
    }

    private String situacaoCobranca(long cobranca) {
        return jdbc.sql("select situacao from cobranca where id = :id")
                .param("id", cobranca)
                .query(String.class)
                .single();
    }

    private void estornarApurada(long id, String motivo, Long autor, Instant agora) {
        jdbc.sql("update comissao set situacao = 'ESTORNADA', motivo = :m, atualizada_em = :agora, versao = versao + 1"
                        + " where id = :id")
                .param("m", motivo)
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .update();
        evento(id, "ESTORNADA", motivo, autor, agora);
    }

    /** Lançamento negativo no primeiro mês aberto, ligado à comissão aprovada ou paga. Um por comissão. */
    private void lancarAjuste(long origem, String motivo, Long autor, Instant agora) {
        Map<String, Object> o = jdbc.sql("select associado_id, vendedor_id, cobranca_id, base_valor, percentual, valor"
                        + " from comissao where id = :id")
                .param("id", origem)
                .query()
                .singleRow();
        YearMonth competencia = metas.primeiroAberto(YearMonth.from(LocalDate.ofInstant(agora, fuso)));
        try {
            jdbc.sql("insert into comissao (tipo, associado_id, vendedor_id, cobranca_id, comissao_origem_id, situacao,"
                            + " competencia, base_valor, percentual, valor, motivo, criada_em, atualizada_em) values"
                            + " ('AJUSTE', :a, :v, :c, :o, 'APURADA', :comp, :base, :p, :valor, :m, :agora, :agora)")
                    .param("a", o.get("associado_id"))
                    .param("v", o.get("vendedor_id"))
                    .param("c", o.get("cobranca_id"))
                    .param("o", origem)
                    .param("comp", competencia.toString())
                    .param("base", ((BigDecimal) o.get("base_valor")).negate())
                    .param("p", o.get("percentual"))
                    .param("valor", ((BigDecimal) o.get("valor")).negate())
                    .param("m", motivo)
                    .param("agora", Timestamp.from(agora))
                    .update();
        } catch (DuplicateKeyException e) {
            return; // o ajuste desta comissão já existe
        }
        long ajuste = jdbc.sql("select id from comissao where comissao_origem_id = :o and tipo = 'AJUSTE'")
                .param("o", origem)
                .query(Long.class)
                .single();
        evento(
                origem,
                "ESTORNO_LANCADO",
                "Ajuste negativo #" + ajuste + " em " + competencia + ": " + motivo,
                autor,
                agora);
        evento(ajuste, "AJUSTE", "Estorno da comissão #" + origem + ": " + motivo, autor, agora);
    }

    // ------------------------------------------------------------------ ações

    /** Estorno manual com motivo: antes da aprovação vira ESTORNADA; depois, ajuste negativo no mês aberto seguinte. */
    public void estornar(long ator, long id, long versao, String motivo) {
        String texto = motivo == null ? "" : motivo.strip();
        if (texto.length() < 5 || texto.length() > 300) {
            throw FalhaGestao.campo("motivo", "Informe o motivo do estorno (5 a 300 caracteres).");
        }
        transacao.executeWithoutResult(status -> {
            Comissao c = exigirVersao(id, versao);
            Instant agora = clock.instant();
            switch (c.situacao()) {
                case APURADA -> estornarApurada(id, texto, ator, agora);
                case APROVADA, PAGA -> {
                    if (jdbc.sql("select count(*) from comissao where comissao_origem_id = :id")
                                    .param("id", id)
                                    .query(Long.class)
                                    .single()
                            > 0) {
                        throw FalhaGestao.conflito("JA_ESTORNADA", "Esta comissão já tem o ajuste de estorno.");
                    }
                    lancarAjuste(id, texto, ator, agora);
                }
                default ->
                    throw FalhaGestao.conflito(
                            "ESTORNO_INVALIDO",
                            "Só comissão apurada, aprovada ou paga pode ser estornada (esta está "
                                    + c.situacao().name().toLowerCase() + ").");
            }
        });
    }

    /**
     * Aprova as comissões apuradas do mês, menos as do próprio aprovador (precisam de outro administrador). Sem
     * nenhuma apurada pendente, o mês fecha: comissões e apuração das metas ficam congeladas.
     */
    public Aprovacao aprovar(long ator, YearMonth competencia) {
        if (competencia.isAfter(YearMonth.from(LocalDate.ofInstant(clock.instant(), fuso)))) {
            throw FalhaGestao.campo("competencia", "Não dá para aprovar um mês que ainda não começou.");
        }
        return transacao.execute(status -> {
            if (metas.fechado(competencia)) {
                throw FalhaGestao.conflito("MES_FECHADO", "O mês " + competencia + " já foi fechado.");
            }
            Instant agora = clock.instant();
            List<Map<String, Object>> apuradas = jdbc.sql("select id, vendedor_id from comissao where competencia = :c"
                            + " and situacao = 'APURADA' for update")
                    .param("c", competencia.toString())
                    .query()
                    .listOfRows();
            int aprovadas = 0;
            int proprias = 0;
            for (Map<String, Object> c : apuradas) {
                long id = ((Number) c.get("id")).longValue();
                if (((Number) c.get("vendedor_id")).longValue() == ator) {
                    proprias++;
                    continue;
                }
                jdbc.sql("update comissao set situacao = 'APROVADA', aprovada_em = :agora, aprovada_por = :ator,"
                                + " atualizada_em = :agora, versao = versao + 1 where id = :id")
                        .param("agora", Timestamp.from(agora))
                        .param("ator", ator)
                        .param("id", id)
                        .update();
                evento(id, "APROVADA", "Aprovação do mês " + competencia, ator, agora);
                aprovadas++;
            }
            boolean fechar = proprias == 0;
            if (fechar) {
                metas.fechar(competencia, ator);
            }
            return new Aprovacao(aprovadas, proprias, fechar);
        });
    }

    /** Registra o pagamento da comissão aprovada (data e referência; sem integração com folha). */
    public void registrarPagamento(long ator, long id, long versao, LocalDate data, String referencia) {
        if (data == null || data.isAfter(LocalDate.ofInstant(clock.instant(), fuso))) {
            throw FalhaGestao.campo("data", "Informe a data do pagamento (até hoje).");
        }
        String ref = referencia == null ? "" : referencia.strip();
        if (ref.isEmpty() || ref.length() > 120) {
            throw FalhaGestao.campo("referencia", "Informe a referência do pagamento (até 120 caracteres).");
        }
        transacao.executeWithoutResult(status -> {
            Comissao c = exigirVersao(id, versao);
            if (c.situacao() != Situacao.APROVADA) {
                throw FalhaGestao.conflito("PAGAMENTO_INVALIDO", "Só comissão aprovada pode ser paga.");
            }
            Instant agora = clock.instant();
            jdbc.sql(
                            "update comissao set situacao = 'PAGA', paga_em = :d, pagamento_referencia = :r,"
                                    + " paga_registrada_por = :ator, atualizada_em = :agora, versao = versao + 1 where id = :id")
                    .param("d", data)
                    .param("r", ref)
                    .param("ator", ator)
                    .param("agora", Timestamp.from(agora))
                    .param("id", id)
                    .update();
            evento(id, "PAGA", "Pago em " + data + " (" + ref + ")", ator, agora);
        });
    }

    // ------------------------------------------------------------------ consultas

    public List<Comissao> listar(YearMonth competencia, Long vendedor, Situacao situacao) {
        List<String> condicoes = new ArrayList<>(List.of("c.situacao <> 'DESCARTADA'"));
        java.util.Map<String, Object> params = new java.util.HashMap<>();
        if (competencia != null) {
            condicoes.add("c.competencia = :comp");
            params.put("comp", competencia.toString());
        }
        if (vendedor != null) {
            condicoes.add("c.vendedor_id = :v");
            params.put("v", vendedor);
        }
        if (situacao != null) {
            condicoes.set(0, "c.situacao = :s");
            params.put("s", situacao.name());
        }
        return jdbc.sql(SELECT + " where " + String.join(" and ", condicoes)
                        + " order by c.competencia desc, c.id desc limit 1000")
                .params(params)
                .query((rs, n) -> comissao(rs))
                .list();
    }

    public Comissao obter(long id) {
        return jdbc.sql(SELECT + " where c.id = :id")
                .param("id", id)
                .query((rs, n) -> comissao(rs))
                .optional()
                .orElseThrow(() -> FalhaGestao.naoEncontrado("COMISSAO_NAO_ENCONTRADA", "Comissão não encontrada."));
    }

    public List<Evento> eventos(long id) {
        return jdbc.sql(
                        "select tipo, detalhe, autor_usuario_id, ocorrido_em from comissao_evento where comissao_id = :id"
                                + " order by ocorrido_em, id")
                .param("id", id)
                .query((rs, n) -> new Evento(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getObject(3, Long.class),
                        rs.getTimestamp(4).toInstant()))
                .list();
    }

    /** Por vendedor no mês: associados, principal recebido e comissão (com ajustes; sem estornadas). */
    public List<ResumoVendedor> resumo(YearMonth competencia) {
        return jdbc.sql("select vendedor_id, sum(case when tipo = 'NORMAL' then 1 else 0 end) associados,"
                        + " coalesce(sum(base_valor), 0) recebido, coalesce(sum(valor), 0) comissao from comissao"
                        + " where competencia = :c and situacao in ('APURADA', 'APROVADA', 'PAGA')"
                        + " group by vendedor_id order by comissao desc")
                .param("c", competencia.toString())
                .query((rs, n) ->
                        new ResumoVendedor(rs.getLong(1), rs.getLong(2), rs.getBigDecimal(3), rs.getBigDecimal(4)))
                .list();
    }

    private Comissao exigirVersao(long id, long versao) {
        Comissao c = jdbc.sql(SELECT + " where c.id = :id for update of c")
                .param("id", id)
                .query((rs, n) -> comissao(rs))
                .optional()
                .orElseThrow(() -> FalhaGestao.naoEncontrado("COMISSAO_NAO_ENCONTRADA", "Comissão não encontrada."));
        if (c.versao() != versao) {
            throw FalhaGestao.concorrente();
        }
        return c;
    }

    private void evento(long comissao, String tipo, String detalhe, Long autor, Instant agora) {
        jdbc.sql("insert into comissao_evento (comissao_id, tipo, detalhe, autor_usuario_id, ocorrido_em)"
                        + " values (:c, :t, :d, :a, :agora)")
                .param("c", comissao)
                .param("t", tipo)
                .param("d", detalhe == null || detalhe.length() <= 300 ? detalhe : detalhe.substring(0, 300))
                .param("a", autor)
                .param("agora", Timestamp.from(agora))
                .update();
    }

    private static final String SELECT =
            "select c.*, a.nome associado_nome, b.codigo cobranca_codigo from comissao c join associado a on a.id = c.associado_id join cobranca b on b.id ="
                    + " c.cobranca_id";

    private static Comissao comissao(java.sql.ResultSet rs) throws java.sql.SQLException {
        String comp = rs.getString("competencia");
        java.sql.Date paga = rs.getDate("paga_em");
        Timestamp aprovada = rs.getTimestamp("aprovada_em");
        return new Comissao(
                rs.getLong("id"),
                rs.getString("tipo"),
                rs.getLong("associado_id"),
                rs.getString("associado_nome"),
                rs.getLong("vendedor_id"),
                rs.getLong("cobranca_id"),
                IndicadoresComerciais.referenciaCobranca(rs.getString("cobranca_codigo"), rs.getLong("cobranca_id")),
                rs.getObject("comissao_origem_id", Long.class),
                Situacao.valueOf(rs.getString("situacao")),
                comp == null ? null : YearMonth.parse(comp),
                rs.getBigDecimal("base_valor"),
                rs.getObject("percentual", Integer.class),
                rs.getBigDecimal("valor"),
                rs.getString("motivo"),
                aprovada == null ? null : aprovada.toInstant(),
                rs.getObject("aprovada_por", Long.class),
                paga == null ? null : paga.toLocalDate(),
                rs.getString("pagamento_referencia"),
                rs.getTimestamp("criada_em").toInstant(),
                rs.getLong("versao"));
    }
}

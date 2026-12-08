package br.com.emconta.faturamento;

import br.com.emconta.faturamento.cobrancas.ConsultaCobrancas;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * API pública do faturamento para a API do cliente (RN-APP-03 e RN-APP-04). Tudo é filtrado pelo associado do
 * acesso autenticado; id de outro associado devolve vazio.
 *
 * <ul>
 *   <li>Faturas da concessionária: só a versão vigente e conferida de cada UC e competência.
 *   <li>Cobranças: só as disponibilizadas ao associado, e nunca as em PROCESSANDO, FALHA ou com emissão incerta
 *       (podem não ter boleto válido). Linha digitável, Pix e PDF só enquanto a cobrança pode ser paga
 *       (AGUARDANDO, VENCIDA ou PARCIAL).
 *   <li>Energia: consumo e energia compensada por UC e competência, vindos das faturas conferidas. Créditos, saldo
 *       e geração dependem do módulo de geração, ainda não entregue.
 * </ul>
 */
@Component
public class FaturamentoCliente {

    /** Situações em que o boleto ainda pode ser pago: só nelas os meios de pagamento são mostrados. */
    public static final Set<String> PAGAVEIS = Set.of("AGUARDANDO", "VENCIDA", "PARCIAL");

    private final JdbcClient jdbc;
    private final ArmazenamentoObjetos armazenamento;
    private final ConsultaCobrancas cobrancas;

    FaturamentoCliente(JdbcClient jdbc, ArmazenamentoObjetos armazenamento, ConsultaCobrancas cobrancas) {
        this.jdbc = jdbc;
        this.armazenamento = armazenamento;
        this.cobrancas = cobrancas;
    }

    public record Fatura(
            long id,
            long ucId,
            String ucNumero,
            String competencia,
            BigDecimal valorConta,
            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,
            BigDecimal consumoKwh,
            BigDecimal energiaCompensadaKwh,
            boolean temPdf) {}

    public record ArquivoFatura(String nome, long tamanho, String chave) {}

    public record Cobranca(
            long id,
            String codigo,
            long ucId,
            String ucNumero,
            String competencia,
            String situacao,
            BigDecimal valor,
            LocalDate vencimento,
            BigDecimal energiaKwh,
            String linhaDigitavel,
            String codigoBarras,
            String pixCopiaCola,
            boolean pdfDisponivel,
            BigDecimal valorPago,
            LocalDate dataPagamento,
            boolean faturaSubstituida,
            Instant disponibilizadaEm) {}

    public record Energia(
            long ucId,
            String ucNumero,
            String competencia,
            BigDecimal consumoKwh,
            BigDecimal energiaCompensadaKwh,
            Instant atualizadoEm) {}

    // ------------------------------------------------------------------ faturas da concessionária

    @Transactional(readOnly = true)
    public List<Fatura> faturas(long associado, Long ucId) {
        return jdbc.sql(SELECT_FATURA + " where f.associado_id = :a and f.vigente and f.conferencia = 'CONFERIDA'"
                        + (ucId == null ? "" : " and f.uc_id = :uc")
                        + " order by f.competencia desc, u.numero limit 500")
                .param("a", associado)
                .params(ucId == null ? java.util.Map.of() : java.util.Map.of("uc", ucId))
                .query(FaturamentoCliente::fatura)
                .list();
    }

    @Transactional(readOnly = true)
    public Optional<ArquivoFatura> arquivoFatura(long associado, long faturaId) {
        return jdbc.sql("select i.nome_arquivo, i.tamanho, i.chave_objeto from fatura_concessionaria f"
                        + " join fatura_importacao i on i.id = f.importacao_id"
                        + " where f.id = :id and f.associado_id = :a and f.vigente and f.conferencia = 'CONFERIDA'")
                .param("id", faturaId)
                .param("a", associado)
                .query((rs, n) -> new ArquivoFatura(rs.getString(1), rs.getLong(2), rs.getString(3)))
                .optional();
    }

    public Optional<ArmazenamentoObjetos.Objeto> abrir(ArquivoFatura arquivo) {
        return armazenamento.abrir(arquivo.chave(), null);
    }

    // ------------------------------------------------------------------ cobranças

    @Transactional(readOnly = true)
    public List<Cobranca> cobrancas(long associado) {
        return jdbc.sql(SELECT_COBRANCA + " where c.associado_id = :a and " + VISIVEL
                        + " order by c.vencimento desc, c.id desc limit 500")
                .param("a", associado)
                .query(FaturamentoCliente::cobranca)
                .list();
    }

    @Transactional(readOnly = true)
    public Optional<Cobranca> cobranca(long associado, long id) {
        return jdbc.sql(SELECT_COBRANCA + " where c.id = :id and c.associado_id = :a and " + VISIVEL)
                .param("id", id)
                .param("a", associado)
                .query(FaturamentoCliente::cobranca)
                .optional();
    }

    /**
     * PDF do boleto, obtido na Solução 360, só de cobrança visível e pagável do associado. Vazio se a cobrança não
     * é dele, não está visível ou não pode mais ser paga.
     */
    public Optional<byte[]> boleto(long associado, long id) {
        Optional<Cobranca> c = cobranca(associado, id);
        if (c.isEmpty() || !c.get().pdfDisponivel()) {
            return Optional.empty();
        }
        return Optional.of(cobrancas.pdf(id));
    }

    // ------------------------------------------------------------------ energia

    @Transactional(readOnly = true)
    public List<Energia> energia(long associado) {
        return jdbc.sql("select f.uc_id, u.numero, f.competencia, f.consumo_kwh, f.energia_compensada_kwh,"
                        + " coalesce(f.conferida_em, f.registrada_em) as atualizado_em from fatura_concessionaria f"
                        + " join unidade_consumidora u on u.id = f.uc_id"
                        + " where f.associado_id = :a and f.vigente and f.conferencia = 'CONFERIDA'"
                        + " order by f.competencia desc, u.numero limit 500")
                .param("a", associado)
                .query((rs, n) -> new Energia(
                        rs.getLong(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getBigDecimal(4),
                        rs.getBigDecimal(5),
                        instante(rs.getTimestamp(6))))
                .list();
    }

    // ------------------------------------------------------------------ apoio

    /** Disponibilizada, com boleto registrado e sem emissão incerta. */
    private static final String VISIVEL =
            "c.disponibilizada_em is not null and c.situacao not in ('PROCESSANDO', 'FALHA')"
                    + " and not c.emissao_incerta";

    private static final String SELECT_FATURA = "select f.id, f.uc_id, u.numero, f.competencia, f.valor_conta,"
            + " f.vencimento, f.leitura_inicio, f.leitura_fim, f.consumo_kwh, f.energia_compensada_kwh,"
            + " f.importacao_id from fatura_concessionaria f join unidade_consumidora u on u.id = f.uc_id";

    private static final String SELECT_COBRANCA = "select c.id, c.codigo, c.uc_id, u.numero, c.competencia,"
            + " c.situacao, c.valor, c.vencimento, c.energia_kwh, c.linha_digitavel, c.codigo_barras, c.pix_copia_cola,"
            + " c.boleto_id_externo, c.valor_pago, coalesce(c.data_compensacao, c.data_baixa) as data_pagamento,"
            + " c.fatura_substituida, c.disponibilizada_em"
            + " from cobranca c join unidade_consumidora u on u.id = c.uc_id";

    private static Fatura fatura(ResultSet rs, int n) throws SQLException {
        return new Fatura(
                rs.getLong("id"),
                rs.getLong("uc_id"),
                rs.getString("numero"),
                rs.getString("competencia"),
                rs.getBigDecimal("valor_conta"),
                rs.getObject("vencimento", LocalDate.class),
                rs.getObject("leitura_inicio", LocalDate.class),
                rs.getObject("leitura_fim", LocalDate.class),
                rs.getBigDecimal("consumo_kwh"),
                rs.getBigDecimal("energia_compensada_kwh"),
                rs.getObject("importacao_id") != null);
    }

    private static Cobranca cobranca(ResultSet rs, int n) throws SQLException {
        String situacao = rs.getString("situacao");
        boolean pagavel = PAGAVEIS.contains(situacao);
        return new Cobranca(
                rs.getLong("id"),
                rs.getString("codigo"),
                rs.getLong("uc_id"),
                rs.getString("numero"),
                rs.getString("competencia"),
                situacao,
                rs.getBigDecimal("valor"),
                rs.getObject("vencimento", LocalDate.class),
                rs.getBigDecimal("energia_kwh"),
                pagavel ? rs.getString("linha_digitavel") : null,
                pagavel ? rs.getString("codigo_barras") : null,
                pagavel ? rs.getString("pix_copia_cola") : null,
                pagavel && rs.getString("boleto_id_externo") != null,
                rs.getBigDecimal("valor_pago"),
                rs.getObject("data_pagamento", LocalDate.class),
                rs.getBoolean("fatura_substituida"),
                instante(rs.getTimestamp("disponibilizada_em")));
    }

    private static Instant instante(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}

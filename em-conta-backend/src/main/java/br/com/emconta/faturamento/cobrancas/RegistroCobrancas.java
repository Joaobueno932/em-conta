package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.faturamento.cobrancas.Cobrancas.Cobranca;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Evento;
import br.com.emconta.faturamento.cobrancas.Cobrancas.OrigemTarifa;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Pagamento;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Situacao;
import br.com.emconta.faturamento.cobrancas.Cobrancas.TipoEvento;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Acesso às tabelas de cobrança; sem regra de negócio. */
@Component
class RegistroCobrancas {

    static final String SELECT = "select * from cobranca c";

    private final JdbcClient jdbc;

    RegistroCobrancas(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Cobranca> obter(long id) {
        return jdbc.sql(SELECT + " where c.id = :id")
                .param("id", id)
                .query(RegistroCobrancas::cobranca)
                .optional();
    }

    Optional<Cobranca> travar(long id) {
        return jdbc.sql(SELECT + " where c.id = :id for update")
                .param("id", id)
                .query(RegistroCobrancas::cobranca)
                .optional();
    }

    Cobranca exigir(long id) {
        return obter(id).orElseThrow(RegistroCobrancas::naoEncontrada);
    }

    static FalhaFaturas naoEncontrada() {
        return FalhaFaturas.naoEncontrado("COBRANCA_NAO_ENCONTRADA", "Cobrança não encontrada.");
    }

    /** Cobrança ativa (não cancelada) da UC e competência. */
    Optional<Cobranca> ativa(long ucId, YearMonth competencia) {
        return jdbc.sql(SELECT + " where c.uc_id = :uc and c.competencia = :competencia and c.situacao <> 'CANCELADA'")
                .param("uc", ucId)
                .param("competencia", competencia.toString())
                .query(RegistroCobrancas::cobranca)
                .optional();
    }

    List<Long> acompanhadas() {
        return jdbc.sql("select id from cobranca where situacao in ('PROCESSANDO', 'AGUARDANDO', 'VENCIDA', 'PARCIAL')"
                        + " order by consultada_em is not null, consultada_em, id limit 500")
                .query(Long.class)
                .list();
    }

    Optional<Long> porBoleto(String boletoId) {
        return jdbc.sql("select id from cobranca where boleto_id_externo = :b")
                .param("b", boletoId)
                .query(Long.class)
                .optional();
    }

    Optional<Long> porTitulo(String tituloId) {
        return jdbc.sql("select id from cobranca where titulo_id_externo = :t")
                .param("t", tituloId)
                .query(Long.class)
                .optional();
    }

    void evento(long cobranca, TipoEvento tipo, String detalhe, Long autor, Instant agora) {
        jdbc.sql("insert into cobranca_evento (cobranca_id, tipo, detalhe, autor_usuario_id, ocorrido_em)"
                        + " values (:c, :tipo, :detalhe, :autor, :agora)")
                .param("c", cobranca)
                .param("tipo", tipo.name())
                .param(
                        "detalhe",
                        detalhe == null || detalhe.length() <= 500 ? detalhe : detalhe.substring(0, 499) + "…")
                .param("autor", autor)
                .param("agora", Timestamp.from(agora))
                .update();
    }

    List<Evento> eventos(long cobranca) {
        return jdbc.sql("select tipo, detalhe, autor_usuario_id, ocorrido_em from cobranca_evento"
                        + " where cobranca_id = :c order by ocorrido_em, id")
                .param("c", cobranca)
                .query((rs, n) -> new Evento(
                        TipoEvento.valueOf(rs.getString(1)),
                        rs.getString(2),
                        rs.getObject(3, Long.class),
                        rs.getTimestamp(4).toInstant()))
                .list();
    }

    Optional<String> pessoaS360(long associadoId) {
        return jdbc.sql("select pessoa_id from pessoa_s360 where associado_id = :a")
                .param("a", associadoId)
                .query(String.class)
                .optional();
    }

    void vincularPessoa(long associadoId, String pessoaId, Instant agora) {
        jdbc.sql("insert into pessoa_s360 (associado_id, pessoa_id, vinculada_em) values (:a, :p, :agora)"
                        + " on duplicate key update pessoa_id = pessoa_id")
                .param("a", associadoId)
                .param("p", pessoaId)
                .param("agora", Timestamp.from(agora))
                .update();
    }

    static Cobranca cobranca(ResultSet rs, int n) throws SQLException {
        return new Cobranca(
                rs.getLong("id"),
                rs.getString("codigo"),
                rs.getLong("associado_id"),
                rs.getLong("uc_id"),
                rs.getLong("fatura_id"),
                YearMonth.parse(rs.getString("competencia")),
                Situacao.valueOf(rs.getString("situacao")),
                rs.getString("modelo_comercial"),
                rs.getBigDecimal("energia_kwh"),
                rs.getBigDecimal("tarifa_kwh"),
                OrigemTarifa.valueOf(rs.getString("tarifa_origem")),
                rs.getBigDecimal("desconto_percentual"),
                rs.getBigDecimal("valor"),
                rs.getObject("vencimento", LocalDate.class),
                rs.getString("titulo_id_externo"),
                rs.getString("boleto_id_externo"),
                rs.getString("linha_digitavel"),
                rs.getString("codigo_barras"),
                rs.getString("pix_copia_cola"),
                rs.getString("nosso_numero"),
                rs.getObject("situacao_titulo_s360", Integer.class),
                rs.getObject("situacao_boleto_s360", Integer.class),
                rs.getObject("status_cnab_s360", Integer.class),
                new Pagamento(
                        rs.getBigDecimal("valor_pago"),
                        rs.getBigDecimal("valor_juros_pago"),
                        rs.getBigDecimal("valor_multa_pago"),
                        rs.getBigDecimal("valor_desconto_pago"),
                        rs.getBigDecimal("valor_acrescimo_pago"),
                        rs.getObject("data_baixa", LocalDate.class),
                        rs.getObject("data_compensacao", LocalDate.class)),
                rs.getBoolean("emissao_incerta"),
                rs.getBoolean("bloqueada_s360"),
                rs.getBoolean("fatura_substituida"),
                rs.getString("falha_motivo"),
                rs.getString("observacao"),
                instante(rs.getTimestamp("disponibilizada_em")),
                rs.getObject("disponibilizada_por", Long.class),
                instante(rs.getTimestamp("consultada_em")),
                instante(rs.getTimestamp("criada_em")),
                rs.getLong("criada_por"),
                rs.getLong("versao"));
    }

    private static Instant instante(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}

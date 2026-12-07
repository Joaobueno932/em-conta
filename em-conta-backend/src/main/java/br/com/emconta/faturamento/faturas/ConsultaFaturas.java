package br.com.emconta.faturamento.faturas;

import br.com.emconta.associados.UnidadesConsumidoras;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.faturamento.faturas.Faturas.Divergencia;
import br.com.emconta.faturamento.faturas.Faturas.Evento;
import br.com.emconta.faturamento.faturas.Faturas.Fatura;
import br.com.emconta.faturamento.faturas.Faturas.IdentificacaoUc;
import br.com.emconta.faturamento.faturas.Faturas.Importacao;
import br.com.emconta.faturamento.faturas.Faturas.ImportacaoResumo;
import br.com.emconta.faturamento.faturas.Faturas.Leitura;
import br.com.emconta.faturamento.faturas.Faturas.Origem;
import br.com.emconta.faturamento.faturas.Faturas.Situacao;
import br.com.emconta.faturamento.faturas.Faturas.TipoEvento;
import br.com.emconta.faturamento.faturas.Faturas.UcNoDocumento;
import br.com.emconta.integracoes.ArmazenamentoObjetos;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consulta de faturas e importações de uma UC. Toda leitura parte da UC da rota, que precisa pertencer
 * ao associado da rota; importação e arquivo de outra UC são "não encontrados" (conhecer o id não basta).
 */
@Service
public class ConsultaFaturas {

    static final String SELECT_FATURA = "select f.id, f.uc_id, f.associado_id, f.origem, f.versao_documento,"
            + " f.vigente, f.substituida_por, f.conferencia, f.conferida_em, f.conferida_por, f.versao, f.competencia,"
            + " f.valor_conta, f.vencimento, f.leitura_inicio, f.leitura_fim, f.consumo_kwh, f.energia_compensada_kwh, f.tarifa_kwh,"
            + " f.origem_dados, f.importacao_id, i.nome_arquivo, f.registrada_em, f.registrada_por"
            + " from fatura_concessionaria f left join fatura_importacao i on i.id = f.importacao_id";

    private static final String SELECT_IMPORTACAO = "select id, situacao, nome_arquivo, tamanho, paginas,"
            + " uc_no_documento, uc_informada, fatura_id, fatura_conflito_id, criado_em, criado_por"
            + " from fatura_importacao";

    private static final TypeReference<Map<String, String>> MAPA = new TypeReference<>() {};
    private static final TypeReference<Map<String, Origem>> ORIGENS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final UnidadesConsumidoras ucs;
    private final ArmazenamentoObjetos armazenamento;
    private final JsonMapper json;

    ConsultaFaturas(JdbcClient jdbc, UnidadesConsumidoras ucs, ArmazenamentoObjetos armazenamento, JsonMapper json) {
        this.jdbc = jdbc;
        this.ucs = ucs;
        this.armazenamento = armazenamento;
        this.json = json;
    }

    /** A UC da rota, se pertencer ao associado da rota. */
    @Transactional(readOnly = true)
    public ResumoUc uc(long associadoId, long ucId) {
        return daRota(ucs.obter(ucId), associadoId);
    }

    @Transactional(readOnly = true)
    public List<Fatura> faturas(long ucId) {
        return jdbc.sql(SELECT_FATURA + " where f.uc_id = :uc and f.vigente order by f.competencia desc, f.id desc")
                .param("uc", ucId)
                .query((rs, n) -> fatura(rs, json))
                .list();
    }

    @Transactional(readOnly = true)
    public List<ImportacaoResumo> importacoes(long ucId) {
        return jdbc.sql(SELECT_IMPORTACAO + " where uc_id = :uc order by criado_em desc, id desc")
                .param("uc", ucId)
                .query(ConsultaFaturas::resumo)
                .list();
    }

    @Transactional(readOnly = true)
    public Importacao importacao(long ucId, long importacaoId) {
        Map<String, Object> linha = jdbc
                .sql("select versao, leitura, uc_documento, uc_informada, uc_informada_por, uc_informada_em,"
                        + " dados_extraidos, pendencias_extracao, dados_conferidos,"
                        + " divergencias, motivo_descarte, encerrado_em, encerrado_por from fatura_importacao"
                        + " where id = :id and uc_id = :uc")
                .param("id", importacaoId)
                .param("uc", ucId)
                .query()
                .listOfRows()
                .stream()
                .findFirst()
                .orElseThrow(ConsultaFaturas::importacaoNaoEncontrada);
        ImportacaoResumo resumo = jdbc.sql(SELECT_IMPORTACAO + " where id = :id")
                .param("id", importacaoId)
                .query(ConsultaFaturas::resumo)
                .single();
        List<Evento> eventos = jdbc.sql(
                        "select tipo, ocorrido_em, autor_usuario_id from fatura_evento where importacao_id = :id"
                                + " order by ocorrido_em, id")
                .param("id", importacaoId)
                .query((rs, n) ->
                        new Evento(TipoEvento.valueOf(rs.getString(1)), instante(rs.getTimestamp(2)), rs.getLong(3)))
                .list();
        String divergencias = (String) linha.get("divergencias");
        Object encerradoPor = linha.get("encerrado_por");
        String pendencias = (String) linha.get("pendencias_extracao");
        return new Importacao(
                resumo,
                ((Number) linha.get("versao")).longValue(),
                Leitura.valueOf((String) linha.get("leitura")),
                (String) linha.get("uc_documento"),
                linha.get("uc_informada") == null
                        ? null
                        : new IdentificacaoUc(
                                (String) linha.get("uc_informada"),
                                ((Number) linha.get("uc_informada_por")).longValue(),
                                instante(linha.get("uc_informada_em"))),
                dados(json, (String) linha.get("dados_extraidos")),
                pendencias == null ? Map.of() : new LinkedHashMap<>(json.readValue(pendencias, MAPA)),
                dados(json, (String) linha.get("dados_conferidos")),
                divergencias == null ? List.of() : Arrays.asList(json.readValue(divergencias, Divergencia[].class)),
                (String) linha.get("motivo_descarte"),
                instante(linha.get("encerrado_em")),
                encerradoPor == null ? null : ((Number) encerradoPor).longValue(),
                eventos);
    }

    @Transactional(readOnly = true)
    public Optional<Fatura> fatura(long ucId, long faturaId) {
        return jdbc.sql(SELECT_FATURA + " where f.id = :id and f.uc_id = :uc")
                .param("id", faturaId)
                .param("uc", ucId)
                .query((rs, n) -> fatura(rs, json))
                .optional();
    }

    /** Arquivo original da importação desta UC, já autorizado pela relação com a UC da rota. */
    public record Arquivo(long importacaoId, String nome, long tamanho, String chave) {}

    @Transactional(readOnly = true)
    public Arquivo arquivo(long ucId, long importacaoId) {
        return jdbc.sql("select id, nome_arquivo, tamanho, chave_objeto from fatura_importacao"
                        + " where id = :id and uc_id = :uc")
                .param("id", importacaoId)
                .param("uc", ucId)
                .query((rs, n) -> new Arquivo(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4)))
                .optional()
                .orElseThrow(ConsultaFaturas::importacaoNaoEncontrada);
    }

    public Optional<ArmazenamentoObjetos.Objeto> abrir(Arquivo arquivo) {
        return armazenamento.abrir(arquivo.chave(), null);
    }

    // ------------------------------------------------------------------ apoio (também da escrita)

    static ResumoUc daRota(Optional<ResumoUc> uc, long associadoId) {
        return uc.filter(u -> u.associadoId() == associadoId)
                .orElseThrow(
                        () -> FalhaFaturas.naoEncontrado("UC_NAO_ENCONTRADA", "Unidade consumidora não encontrada."));
    }

    static FalhaFaturas importacaoNaoEncontrada() {
        return FalhaFaturas.naoEncontrado("IMPORTACAO_NAO_ENCONTRADA", "Importação de fatura não encontrada.");
    }

    static Optional<Fatura> daCompetencia(JdbcClient jdbc, JsonMapper json, long ucId, YearMonth competencia) {
        return jdbc.sql(SELECT_FATURA + " where f.uc_id = :uc and f.competencia = :competencia and f.vigente")
                .param("uc", ucId)
                .param("competencia", competencia.toString())
                .query((rs, n) -> fatura(rs, json))
                .optional();
    }

    static DadosFatura dados(JsonMapper json, String canonico) {
        return canonico == null ? null : DadosFatura.deCanonico(json.readValue(canonico, MAPA));
    }

    static Fatura fatura(ResultSet rs, JsonMapper json) throws SQLException {
        Map<String, Origem> origem = new LinkedHashMap<>(json.readValue(rs.getString("origem_dados"), ORIGENS));
        return new Fatura(
                rs.getLong("id"),
                rs.getLong("uc_id"),
                rs.getLong("associado_id"),
                Faturas.OrigemRegistro.valueOf(rs.getString("origem")),
                rs.getInt("versao_documento"),
                rs.getBoolean("vigente"),
                rs.getObject("substituida_por", Long.class),
                Faturas.Conferencia.valueOf(rs.getString("conferencia")),
                instante(rs.getTimestamp("conferida_em")),
                rs.getObject("conferida_por", Long.class),
                rs.getLong("versao"),
                YearMonth.parse(rs.getString("competencia")),
                rs.getBigDecimal("valor_conta"),
                rs.getObject("vencimento", LocalDate.class),
                rs.getObject("leitura_inicio", LocalDate.class),
                rs.getObject("leitura_fim", LocalDate.class),
                rs.getBigDecimal("consumo_kwh"),
                rs.getBigDecimal("energia_compensada_kwh"),
                rs.getBigDecimal("tarifa_kwh"),
                origem,
                rs.getObject("importacao_id", Long.class),
                rs.getString("nome_arquivo"),
                instante(rs.getTimestamp("registrada_em")),
                rs.getLong("registrada_por"));
    }

    private static ImportacaoResumo resumo(ResultSet rs, int linha) throws SQLException {
        return new ImportacaoResumo(
                rs.getLong("id"),
                Situacao.valueOf(rs.getString("situacao")),
                rs.getString("nome_arquivo"),
                rs.getLong("tamanho"),
                rs.getInt("paginas"),
                UcNoDocumento.valueOf(rs.getString("uc_no_documento")),
                rs.getString("uc_informada") != null,
                rs.getObject("fatura_id", Long.class),
                rs.getObject("fatura_conflito_id", Long.class),
                instante(rs.getTimestamp("criado_em")),
                rs.getLong("criado_por"));
    }

    static Instant instante(Object valor) {
        if (valor instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (valor instanceof java.time.LocalDateTime ldt) {
            return ldt.toInstant(java.time.ZoneOffset.UTC);
        }
        return null;
    }
}

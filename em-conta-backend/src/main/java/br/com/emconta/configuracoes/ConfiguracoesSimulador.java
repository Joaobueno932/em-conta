package br.com.emconta.configuracoes;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Leitura da configuração do simulador para os outros módulos (o simulador e a cobrança). Cada versão vale a partir de
 * {@code vigenteDesde}; numa data vale a de início mais recente até ela (empate: a de maior número). O simulador usa a
 * vigente hoje; a cobrança, a vigente na competência ({@link #vigenteNaCompetencia}).
 */
@Component
public class ConfiguracoesSimulador {

    /** Uma versão gravada. {@code criadaPor} nulo é o sistema (versão inicial). */
    public record Versao(
            int numero,
            LocalDate vigenteDesde,
            ConfiguracaoSimulador configuracao,
            Instant criadaEm,
            Long criadaPor,
            String justificativa) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    ConfiguracoesSimulador(JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    /** A vigente hoje (a do simulador). Sempre existe: a versão 1 começa em 08/04/2026. */
    @Transactional(readOnly = true)
    public Versao vigente() {
        return vigenteEm(LocalDate.now(clock))
                .orElseThrow(() -> new IllegalStateException("Nenhuma configuração do simulador vigente hoje"));
    }

    /** A vigente na data; vazio antes do início da primeira versão. */
    @Transactional(readOnly = true)
    public Optional<Versao> vigenteEm(LocalDate data) {
        return jdbc.sql("select * from configuracao_simulador where vigente_desde <= :d"
                        + " order by vigente_desde desc, versao desc limit 1")
                .param("d", data)
                .query((rs, n) -> versao(rs))
                .optional();
    }

    /**
     * A vigente na competência: a que estava valendo no último dia do mês (um reajuste no meio do mês vale para a
     * competência inteira).
     */
    public Optional<Versao> vigenteNaCompetencia(java.time.YearMonth competencia) {
        return vigenteEm(competencia.atEndOfMonth());
    }

    @Transactional(readOnly = true)
    public Optional<Versao> versao(int numero) {
        return jdbc.sql("select * from configuracao_simulador where versao = :v")
                .param("v", numero)
                .query((rs, n) -> versao(rs))
                .optional();
    }

    /** Todas as versões, da mais recente à mais antiga. */
    @Transactional(readOnly = true)
    public List<Versao> versoes() {
        return jdbc.sql("select * from configuracao_simulador order by versao desc")
                .query((rs, n) -> versao(rs))
                .list();
    }

    private Versao versao(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Versao(
                rs.getInt("versao"),
                rs.getObject("vigente_desde", LocalDate.class),
                ler(rs.getString("conteudo")),
                rs.getTimestamp("criada_em").toInstant(),
                (Long) rs.getObject("criada_por", Long.class),
                rs.getString("justificativa"));
    }

    /** Lê o JSON gravado. */
    public ConfiguracaoSimulador ler(String conteudo) {
        return json.readValue(conteudo, ConfiguracaoSimulador.class);
    }

    /** JSON a gravar. */
    public String escrever(ConfiguracaoSimulador configuracao) {
        return json.writeValueAsString(configuracao);
    }
}

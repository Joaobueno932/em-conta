package br.com.emconta.configuracoes.nucleo;

import br.com.emconta.configuracoes.ParametroSistema;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Area;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Parâmetros do sistema (US-POR-05). Alterar exige justificativa (mínimo de 10 caracteres), confere a versão lida
 * e os limites do catálogo, e registra antes, depois, autor e instante na auditoria. Um parâmetro sem valor
 * (documento não definiu) aparece como pendente até o administrador preencher; depois não pode voltar a vazio.
 */
@Service
public class Parametros {

    static final int JUSTIFICATIVA_MINIMA = 10;

    public record Vigente(
            ParametroSistema parametro, Integer valor, Instant atualizadoEm, Long atualizadoPor, long versao) {}

    private final JdbcClient jdbc;
    private final AuditoriaConfiguracao auditoria;
    private final Clock clock;

    Parametros(JdbcClient jdbc, AuditoriaConfiguracao auditoria, Clock clock) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Todos os parâmetros do catálogo, na ordem dele. */
    @Transactional(readOnly = true)
    public List<Vigente> listar() {
        Map<String, Vigente> porChave = jdbc
                .sql("select * from parametro_sistema")
                .query((rs, linha) -> vigente(rs.getString("chave"), rs))
                .list()
                .stream()
                .filter(v -> v != null)
                .collect(Collectors.toMap(v -> v.parametro().name(), Function.identity()));
        return Arrays.stream(ParametroSistema.values())
                .map(p -> porChave.getOrDefault(p.name(), new Vigente(p, null, null, null, 0)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Vigente obter(ParametroSistema parametro) {
        return ler(parametro, false);
    }

    @Transactional
    public Vigente alterar(long autor, ParametroSistema parametro, long versao, Integer valor, String justificativa) {
        String motivo = Textos.limpar(justificativa);
        if (motivo == null || motivo.length() < JUSTIFICATIVA_MINIMA) {
            throw FalhaConfiguracao.campoInvalido(
                    "justificativa", "Informe a justificativa da alteração (mínimo de 10 caracteres).");
        }
        if (motivo.length() > 500) {
            throw FalhaConfiguracao.campoInvalido("justificativa", "Use no máximo 500 caracteres.");
        }
        if (valor == null) {
            throw FalhaConfiguracao.campoInvalido("valor", "Informe o valor do parâmetro.");
        }
        if (valor < parametro.minimo() || valor > parametro.maximo()) {
            throw FalhaConfiguracao.campoInvalido(
                    "valor", "Informe um valor entre " + parametro.minimo() + " e " + parametro.maximo() + ".");
        }
        Vigente atual = ler(parametro, true);
        if (atual.versao() != versao) {
            throw FalhaConfiguracao.conflitoConcorrente();
        }
        if (valor.equals(atual.valor())) {
            return atual;
        }
        Instant agora = clock.instant();
        jdbc.sql("update parametro_sistema set valor = :valor, atualizado_em = :agora, atualizado_por = :autor,"
                        + " versao = versao + 1 where chave = :chave")
                .param("valor", valor)
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("chave", parametro.name())
                .update();
        auditoria.registrar(
                agora,
                autor,
                Area.PARAMETROS,
                parametro.name(),
                "valor",
                atual.valor() == null ? null : atual.valor().toString(),
                valor.toString(),
                motivo);
        return ler(parametro, false);
    }

    private Vigente ler(ParametroSistema parametro, boolean travar) {
        return jdbc.sql("select * from parametro_sistema where chave = :chave" + (travar ? " for update" : ""))
                .param("chave", parametro.name())
                .query((rs, linha) -> vigente(parametro.name(), rs))
                .optional()
                .orElseThrow(
                        () -> FalhaConfiguracao.naoEncontrado("PARAMETRO_NAO_ENCONTRADO", "Parâmetro não encontrado."));
    }

    private static Vigente vigente(String chave, java.sql.ResultSet rs) throws java.sql.SQLException {
        ParametroSistema parametro;
        try {
            parametro = ParametroSistema.valueOf(chave);
        } catch (IllegalArgumentException e) {
            // Chave antiga, fora do catálogo: não aparece.
            return null;
        }
        Timestamp atualizado = rs.getTimestamp("atualizado_em");
        return new Vigente(
                parametro,
                (Integer) rs.getObject("valor", Integer.class),
                atualizado == null ? null : atualizado.toInstant(),
                (Long) rs.getObject("atualizado_por", Long.class),
                rs.getLong("versao"));
    }
}

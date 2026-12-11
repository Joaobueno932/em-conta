package br.com.emconta.configuracoes.nucleo;

import br.com.emconta.configuracoes.Abrangencia;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Acao;
import br.com.emconta.configuracoes.nucleo.AuditoriaConfiguracao.Area;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tabela de feriados (Configurações), base do calendário de dias úteis. Um feriado vigente por data. Incluir, alterar
 * e excluir exigem justificativa (10 a 500 caracteres) e vão para a auditoria de configurações; a exclusão só marca a
 * linha.
 */
@Service
public class Feriados {

    static final int MAXIMO_NOME = 80;

    public record Feriado(
            long id,
            LocalDate data,
            String nome,
            Abrangencia abrangencia,
            Instant atualizadoEm,
            Long atualizadoPor,
            long versao) {}

    private final JdbcClient jdbc;
    private final AuditoriaConfiguracao auditoria;
    private final Clock clock;

    Feriados(JdbcClient jdbc, AuditoriaConfiguracao auditoria, Clock clock) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Feriados vigentes do ano, por data. */
    @Transactional(readOnly = true)
    public List<Feriado> listar(int ano) {
        return jdbc.sql("select * from feriado where excluido_em is null and data between :de and :ate order by data")
                .param("de", LocalDate.of(ano, 1, 1))
                .param("ate", LocalDate.of(ano, 12, 31))
                .query((rs, n) -> feriado(rs))
                .list();
    }

    @Transactional
    public Feriado incluir(long autor, LocalDate data, String nome, Abrangencia abrangencia, String justificativa) {
        String motivo = justificativa(justificativa);
        String limpo = validar(data, nome, abrangencia);
        Instant agora = clock.instant();
        try {
            jdbc.sql("insert into feriado (data, nome, abrangencia, criado_em, criado_por, atualizado_em,"
                            + " atualizado_por) values (:data, :nome, :abrangencia, :agora, :autor, :agora, :autor)")
                    .param("data", data)
                    .param("nome", limpo)
                    .param("abrangencia", abrangencia.name())
                    .param("agora", Timestamp.from(agora))
                    .param("autor", autor)
                    .update();
        } catch (DuplicateKeyException e) {
            throw dataRepetida();
        }
        Feriado novo = jdbc.sql("select * from feriado where data_vigente = :data")
                .param("data", data)
                .query((rs, n) -> feriado(rs))
                .single();
        auditoria.registrar(
                agora, autor, Area.FERIADOS, Acao.INCLUSAO, data.toString(), "feriado", null, descrever(novo), motivo);
        return novo;
    }

    @Transactional
    public Feriado alterar(
            long autor,
            long id,
            Long versao,
            LocalDate data,
            String nome,
            Abrangencia abrangencia,
            String justificativa) {
        if (versao == null) {
            throw FalhaConfiguracao.campoInvalido("versao", "Informe a versão lida.");
        }
        String motivo = justificativa(justificativa);
        String limpo = validar(data, nome, abrangencia);
        Feriado atual = travar(id);
        if (atual.versao() != versao) {
            throw FalhaConfiguracao.conflitoConcorrente();
        }
        if (atual.data().equals(data) && atual.nome().equals(limpo) && atual.abrangencia() == abrangencia) {
            return atual;
        }
        Instant agora = clock.instant();
        try {
            jdbc.sql("update feriado set data = :data, nome = :nome, abrangencia = :abrangencia,"
                            + " atualizado_em = :agora, atualizado_por = :autor, versao = versao + 1 where id = :id")
                    .param("data", data)
                    .param("nome", limpo)
                    .param("abrangencia", abrangencia.name())
                    .param("agora", Timestamp.from(agora))
                    .param("autor", autor)
                    .param("id", id)
                    .update();
        } catch (DuplicateKeyException e) {
            throw dataRepetida();
        }
        Feriado novo = travar(id);
        auditoria.registrar(
                agora,
                autor,
                Area.FERIADOS,
                Acao.ALTERACAO,
                data.toString(),
                "feriado",
                descrever(atual),
                descrever(novo),
                motivo);
        return novo;
    }

    @Transactional
    public void excluir(long autor, long id, long versao, String justificativa) {
        String motivo = justificativa(justificativa);
        Feriado atual = travar(id);
        if (atual.versao() != versao) {
            throw FalhaConfiguracao.conflitoConcorrente();
        }
        Instant agora = clock.instant();
        jdbc.sql("update feriado set excluido_em = :agora, excluido_por = :autor, versao = versao + 1 where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("id", id)
                .update();
        auditoria.registrar(
                agora,
                autor,
                Area.FERIADOS,
                Acao.EXCLUSAO,
                atual.data().toString(),
                "feriado",
                descrever(atual),
                null,
                motivo);
    }

    private Feriado travar(long id) {
        return jdbc.sql("select * from feriado where id = :id and excluido_em is null for update")
                .param("id", id)
                .query((rs, n) -> feriado(rs))
                .optional()
                .orElseThrow(
                        () -> FalhaConfiguracao.naoEncontrado("FERIADO_NAO_ENCONTRADO", "Feriado não encontrado."));
    }

    private static String validar(LocalDate data, String nome, Abrangencia abrangencia) {
        if (data == null) {
            throw FalhaConfiguracao.campoInvalido("data", "Informe a data do feriado.");
        }
        String limpo = Textos.limpar(nome);
        if (limpo == null) {
            throw FalhaConfiguracao.campoInvalido("nome", "Informe o nome do feriado.");
        }
        if (limpo.length() > MAXIMO_NOME) {
            throw FalhaConfiguracao.campoInvalido("nome", "Use no máximo " + MAXIMO_NOME + " caracteres.");
        }
        if (abrangencia == null) {
            throw FalhaConfiguracao.campoInvalido("abrangencia", "Informe a abrangência do feriado.");
        }
        return limpo;
    }

    private static String justificativa(String texto) {
        String motivo = Textos.limpar(texto);
        if (motivo == null || motivo.length() < Parametros.JUSTIFICATIVA_MINIMA) {
            throw FalhaConfiguracao.campoInvalido(
                    "justificativa", "Informe a justificativa da alteração (mínimo de 10 caracteres).");
        }
        if (motivo.length() > 500) {
            throw FalhaConfiguracao.campoInvalido("justificativa", "Use no máximo 500 caracteres.");
        }
        return motivo;
    }

    private static FalhaConfiguracao dataRepetida() {
        return new FalhaConfiguracao(
                HttpStatus.CONFLICT, "FERIADO_JA_CADASTRADO", "data", "Já existe um feriado nesta data.");
    }

    private static String descrever(Feriado f) {
        return f.data() + " " + f.nome() + " (" + f.abrangencia().rotulo() + ")";
    }

    private static Feriado feriado(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Feriado(
                rs.getLong("id"),
                rs.getObject("data", LocalDate.class),
                rs.getString("nome"),
                Abrangencia.valueOf(rs.getString("abrangencia")),
                rs.getTimestamp("atualizado_em").toInstant(),
                (Long) rs.getObject("atualizado_por", Long.class),
                rs.getLong("versao"));
    }
}

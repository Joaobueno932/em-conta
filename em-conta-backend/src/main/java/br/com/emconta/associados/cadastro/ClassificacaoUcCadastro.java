package br.com.emconta.associados.cadastro;

import br.com.emconta.associados.cadastro.PendenciasCadastro.Categoria;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Regra;
import br.com.emconta.configuracoes.ClassificacaoTarifaria;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classificação tarifária da UC fora da tela da UC: lote por planilha e fatura lida. A fatura só preenche a vazia; se
 * divergir da informada, abre pendência e não altera nada. Toda mudança entra no histórico.
 */
@Component
public class ClassificacaoUcCadastro {

    /** O que a fatura lida fez na classificação da UC. */
    public enum ResultadoFatura {
        PREENCHIDA,
        IGUAL,
        DIVERGENTE
    }

    private record Uc(long associadoId, String numero, String classificacao) {}

    private final JdbcClient jdbc;
    private final HistoricoCadastro historico;
    private final PendenciasCadastro pendencias;
    private final Clock clock;

    ClassificacaoUcCadastro(JdbcClient jdbc, HistoricoCadastro historico, PendenciasCadastro pendencias, Clock clock) {
        this.jdbc = jdbc;
        this.historico = historico;
        this.pendencias = pendencias;
        this.clock = clock;
    }

    /** Lote: grava a classificação informada, mesmo que a UC já tenha outra. @return true se mudou */
    @Transactional
    public boolean definir(long autor, long ucId, ClassificacaoTarifaria classificacao) {
        Uc uc = travar(ucId);
        if (classificacao.name().equals(uc.classificacao())) {
            return false;
        }
        gravar(autor, ucId, uc, classificacao);
        return true;
    }

    /**
     * Classificação lida numa fatura da UC: preenche a vazia; igual não muda nada; diferente abre a pendência
     * "classificação divergente" (uma por UC e classificação lida) e mantém a da UC.
     */
    @Transactional
    public ResultadoFatura conferirPelaFatura(long autor, long ucId, ClassificacaoTarifaria lida, String competencia) {
        Uc uc = travar(ucId);
        if (uc.classificacao() == null) {
            gravar(autor, ucId, uc, lida);
            return ResultadoFatura.PREENCHIDA;
        }
        if (lida.name().equals(uc.classificacao())) {
            return ResultadoFatura.IGUAL;
        }
        ClassificacaoTarifaria atual = ClassificacaoTarifaria.valueOf(uc.classificacao());
        pendencias.abrirAutomatica(
                uc.associadoId(),
                Categoria.UC,
                Regra.CLASSIFICACAO_DIVERGENTE,
                "UC " + uc.numero() + " " + lida.name(),
                "Classificação tarifária da UC " + uc.numero() + " (" + atual.name() + ") diferente da fatura "
                        + competencia + " (" + lida.name() + "): confira e corrija a UC se for o caso");
        return ResultadoFatura.DIVERGENTE;
    }

    @Transactional(readOnly = true)
    public Optional<ClassificacaoTarifaria> classificacao(long ucId) {
        return jdbc.sql("select classificacao_tarifaria from unidade_consumidora where id = :id")
                .param("id", ucId)
                .query((rs, n) -> Optional.ofNullable(rs.getString(1)).map(ClassificacaoTarifaria::valueOf))
                .optional()
                .flatMap(o -> o);
    }

    private Uc travar(long ucId) {
        return jdbc.sql("select associado_id, numero, classificacao_tarifaria from unidade_consumidora where id = :id"
                        + " for update")
                .param("id", ucId)
                .query((rs, n) -> new Uc(rs.getLong(1), rs.getString(2), rs.getString(3)))
                .optional()
                .orElseThrow(
                        () -> FalhaCadastro.naoEncontrado("UC_NAO_ENCONTRADA", "Unidade consumidora não encontrada."));
    }

    private void gravar(long autor, long ucId, Uc uc, ClassificacaoTarifaria nova) {
        jdbc.sql("update unidade_consumidora set classificacao_tarifaria = :c, atualizado_em = :agora,"
                        + " atualizado_por = :autor, versao = versao + 1 where id = :id")
                .param("c", nova.name())
                .param("agora", Timestamp.from(clock.instant()))
                .param("autor", autor)
                .param("id", ucId)
                .update();
        String antes = uc.classificacao() == null
                ? null
                : ClassificacaoTarifaria.valueOf(uc.classificacao()).rotulo();
        historico.registrar(
                uc.associadoId(),
                ucId,
                null,
                "UC " + uc.numero(),
                AcaoHistorico.UC_ALTERADA,
                autor,
                new HistoricoCadastro.Diferencas().comparar("classificacaoTarifaria", antes, nova.rotulo()));
    }
}

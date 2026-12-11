package br.com.emconta.associados.cadastro;

import br.com.emconta.associados.ModeloComercial;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Modelo comercial do associado, editado à parte da ficha (o formulário de edição não o envia). Os associados
 * já existentes ficam sem modelo até alguém informar; nada é presumido. A troca entra no histórico.
 */
@Component
public class ModeloComercialAssociado {

    private final JdbcClient jdbc;
    private final HistoricoCadastro historico;
    private final Clock clock;

    ModeloComercialAssociado(JdbcClient jdbc, HistoricoCadastro historico, Clock clock) {
        this.jdbc = jdbc;
        this.historico = historico;
        this.clock = clock;
    }

    /** Define (ou limpa, com nulo) o modelo; {@code versao} é a da ficha lida. */
    @Transactional
    public void definir(long autor, long associadoId, long versao, ModeloComercial modelo) {
        String atual = jdbc.sql("select modelo_comercial from associado where id = :id for update")
                .param("id", associadoId)
                .query((rs, n) -> {
                    String valor = rs.getString(1);
                    return valor == null ? "" : valor;
                })
                .optional()
                .orElseThrow(
                        () -> FalhaCadastro.naoEncontrado("ASSOCIADO_NAO_ENCONTRADO", "Associado não encontrado."));
        if (modelo == ModeloComercial.LOCACAO) {
            exigirUsinasExclusivas(associadoId);
        } else {
            exigirUmaUsinaPorUc(associadoId);
        }
        Instant agora = clock.instant();
        int alterados = jdbc.sql("update associado set modelo_comercial = :modelo, atualizado_em = :agora,"
                        + " atualizado_por = :autor, versao = versao + 1 where id = :id and versao = :versao")
                .param("modelo", modelo == null ? null : modelo.name())
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("id", associadoId)
                .param("versao", versao)
                .update();
        if (alterados == 0) {
            throw FalhaCadastro.conflitoConcorrente();
        }
        String antes = atual.isEmpty() ? null : ModeloComercial.valueOf(atual).rotulo();
        String depois = modelo == null ? null : modelo.rotulo();
        HistoricoCadastro.Diferencas diferencas =
                new HistoricoCadastro.Diferencas().comparar("modeloComercial", antes, depois);
        if (!diferencas.vazia()) {
            historico.registrar(associadoId, null, null, null, AcaoHistorico.ASSOCIADO_ALTERADO, autor, diferencas);
        }
    }

    /** Lote por planilha e importação: sem conferência de versão. @return true se mudou */
    @Transactional
    public boolean definirSemVersao(long autor, long associadoId, ModeloComercial modelo) {
        long versao = jdbc.sql("select versao from associado where id = :id for update")
                .param("id", associadoId)
                .query(Long.class)
                .optional()
                .orElseThrow(
                        () -> FalhaCadastro.naoEncontrado("ASSOCIADO_NAO_ENCONTRADO", "Associado não encontrado."));
        String atual = jdbc.sql("select coalesce(modelo_comercial, '') from associado where id = :id")
                .param("id", associadoId)
                .query(String.class)
                .single();
        if (atual.equals(modelo == null ? "" : modelo.name())) {
            return false;
        }
        definir(autor, associadoId, versao, modelo);
        return true;
    }

    /**
     * Locação: o cliente aluga uma ou mais usinas inteiras e exclusivas. Pode ter várias usinas, mas cada usina locada
     * tem um só associado, então as usinas em que ele tem UC vigente não podem ter UC vigente de outro associado.
     */
    /** Fora da locação a UC fica em uma usina por vez: sair da locação exige encerrar antes os vínculos a mais. */
    void exigirUmaUsinaPorUc(long associadoId) {
        long ucs = jdbc.sql("select count(*) from (select uc_id from vinculo_uc_usina where fim is null"
                        + " and associado_id = :a group by uc_id having count(*) > 1) x")
                .param("a", associadoId)
                .query(Long.class)
                .single();
        if (ucs > 0) {
            throw FalhaCadastro.regraViolada(
                    "UC_COM_VARIAS_USINAS",
                    "Só a locação permite várias usinas na mesma UC: encerre os vínculos a mais antes de trocar o"
                            + " modelo.");
        }
    }

    void exigirUsinasExclusivas(long associadoId) {
        long compartilhadas = jdbc.sql("select count(distinct v.usina_id) from vinculo_uc_usina v where v.fim is null"
                        + " and v.associado_id = :a and exists (select 1 from vinculo_uc_usina o where o.fim is null"
                        + " and o.usina_id = v.usina_id and o.associado_id <> :a)")
                .param("a", associadoId)
                .query(Long.class)
                .single();
        if (compartilhadas > 0) {
            throw FalhaCadastro.regraViolada(
                    "USINA_LOCADA_COMPARTILHADA",
                    "Locação exige usinas exclusivas: há usina do associado com UC de outro associado.");
        }
    }
}

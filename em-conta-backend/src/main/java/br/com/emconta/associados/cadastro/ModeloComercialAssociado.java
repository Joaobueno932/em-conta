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
}

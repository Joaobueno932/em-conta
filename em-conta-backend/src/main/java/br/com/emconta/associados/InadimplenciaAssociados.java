package br.com.emconta.associados;

import br.com.emconta.associados.cadastro.DadosComerciaisAssociado;
import br.com.emconta.associados.cadastro.PendenciasCadastro;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Categoria;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Regra;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * API pública para o acompanhamento de inadimplência (módulo de faturamento) mexer no associado: marcas de
 * negativação, exclusão da usina por inadimplência e a pendência de retirar protesto/negativação. Cada mudança entra
 * no histórico do associado.
 */
@Component
public class InadimplenciaAssociados {

    private final DadosComerciaisAssociado dados;
    private final PendenciasCadastro pendencias;

    InadimplenciaAssociados(DadosComerciaisAssociado dados, PendenciasCadastro pendencias) {
        this.dados = dados;
        this.pendencias = pendencias;
    }

    /** Marcas de negativação atuais (SCPC, protesto, cobrança judicial). */
    public List<MarcaNegativacao> marcas(long associadoId) {
        return dados.obter(associadoId).negativacao();
    }

    /** Marca "Descadastrar" com o motivo inadimplência e pendência do rateio. Devolve se a marca entrou agora. */
    public boolean excluirDaUsina(long autor, long associadoId, String detalhe) {
        return dados.descadastrarPorInadimplencia(autor, associadoId, detalhe);
    }

    /** Inclui e retira marcas de negativação por uma ação registrada no caso. */
    public void ajustarMarcas(
            long autor,
            long associadoId,
            Set<MarcaNegativacao> incluir,
            Set<MarcaNegativacao> retirar,
            LocalDate data,
            String detalhe) {
        dados.ajustarMarcas(autor, associadoId, incluir, retirar, data, detalhe);
    }

    /**
     * Pendência "retirar protesto/negativação" (uma aberta por associado e caso). Resolvida por uma pessoa, com
     * motivo, depois de registrar a retirada.
     *
     * @return id da pendência (ou -1 se outra transação a abriu ao mesmo tempo)
     */
    public long retirarProtestoNegativacao(long associadoId, long casoId, String descricao) {
        return pendencias.abrirAutomatica(
                associadoId, Categoria.FINANCEIRO, Regra.RETIRAR_PROTESTO_NEGATIVACAO, "CASO-" + casoId, descricao);
    }

    /** Protesto e negativação retirados (não resta marca SCPC nem protesto): fecha a pendência de retirada. */
    public void retiradaConcluida(long associadoId) {
        pendencias.fecharAutomatica(
                associadoId,
                Regra.RETIRAR_PROTESTO_NEGATIVACAO,
                "Protesto e negativação retirados (ação registrada no caso de inadimplência).");
    }
}

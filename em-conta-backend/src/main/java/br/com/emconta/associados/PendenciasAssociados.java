package br.com.emconta.associados;

import br.com.emconta.associados.cadastro.PendenciasCadastro;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Categoria;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Regra;
import org.springframework.stereotype.Component;

/**
 * API pública para outros módulos abrirem pendências automáticas no associado (M7). Uma aberta por associado,
 * regra e referência; abrir de novo a mesma não duplica.
 */
@Component
public class PendenciasAssociados {

    private final PendenciasCadastro pendencias;

    PendenciasAssociados(PendenciasCadastro pendencias) {
        this.pendencias = pendencias;
    }

    /** Cobrança a revisar (ex.: título bloqueado na Solução 360). Resolvida por uma pessoa, com motivo. */
    public void revisarCobranca(long associadoId, String codigoCobranca, String descricao) {
        pendencias.abrirAutomatica(
                associadoId, Categoria.FINANCEIRO, Regra.REVISAO_COBRANCA, codigoCobranca, descricao);
    }

    /**
     * Pedido de alteração cadastral do cliente (RN-APP-06): não altera o cadastro; a equipe confere, aplica pela
     * tela do associado e resolve a pendência com o motivo. Uma por pedido ({@code referencia}).
     *
     * @return id da pendência
     */
    public long alteracaoSolicitadaPeloCliente(long associadoId, String referencia, String descricao) {
        return pendencias.abrirAutomatica(
                associadoId, Categoria.CADASTRO, Regra.ALTERACAO_CLIENTE, referencia, descricao);
    }

    /** Associado com a primeira cobrança emitida e sem vendedor: a comissão não nasce (M13). */
    public void semVendedor(long associadoId) {
        pendencias.abrirAutomatica(
                associadoId,
                Categoria.CADASTRO,
                Regra.SEM_VENDEDOR,
                null,
                "Sem vendedor no cadastro: a comissão da primeira cobrança não foi gerada");
    }

    /** O vendedor foi informado e a comissão nasceu: fecha a pendência "sem vendedor". */
    public void vendedorInformado(long associadoId) {
        pendencias.fecharAutomatica(
                associadoId, Regra.SEM_VENDEDOR, "Vendedor informado no cadastro; a comissão foi gerada.");
    }

    /** Dados do pagador incompletos (DP-12). Fecha sozinha quando o endereço é completado no cadastro. */
    public void dadosPagadorIncompletos(long associadoId, String descricao) {
        pendencias.abrirAutomatica(associadoId, Categoria.CADASTRO, Regra.DADOS_PAGADOR, null, descricao);
    }
}

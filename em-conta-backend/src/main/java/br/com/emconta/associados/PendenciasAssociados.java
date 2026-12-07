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

    /** Dados do pagador incompletos (DP-12). Fecha sozinha quando o endereço é completado no cadastro. */
    public void dadosPagadorIncompletos(long associadoId, String descricao) {
        pendencias.abrirAutomatica(associadoId, Categoria.CADASTRO, Regra.DADOS_PAGADOR, null, descricao);
    }
}

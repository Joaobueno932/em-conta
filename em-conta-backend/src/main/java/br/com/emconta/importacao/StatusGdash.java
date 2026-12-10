package br.com.emconta.importacao;

import br.com.emconta.associados.ModeloComercial;
import br.com.emconta.associados.SituacaoAssociado;
import br.com.emconta.comercial.OportunidadesGdash;
import java.util.Optional;

/**
 * "STATUS DO CLIENTE" do GDASH → destino no sistema (tabela aprovada em 10/12/2026). Quem ainda não assinou vai para o
 * funil; quem assinou vira associado; GERADORA não entra; vazio ou desconhecido vai para o relatório.
 */
record StatusGdash(
        Destino destino,
        SituacaoAssociado situacao,
        OportunidadesGdash.Etapa etapa,
        boolean descadastrar,
        String tag,
        ModeloComercial modelo) {

    enum Destino {
        ASSOCIADO,
        OPORTUNIDADE,
        IGNORADO
    }

    static final String TAG_COMPENSACAO = "Compensação de créditos";

    private static StatusGdash associado(SituacaoAssociado situacao) {
        return new StatusGdash(Destino.ASSOCIADO, situacao, null, false, null, null);
    }

    private static StatusGdash oportunidade(OportunidadesGdash.Etapa etapa) {
        return new StatusGdash(Destino.OPORTUNIDADE, null, etapa, false, null, null);
    }

    static Optional<StatusGdash> de(String texto) {
        return Optional.ofNullable(
                switch (Normalizacao.rotulo(texto)) {
                    case "ATIVO" -> associado(SituacaoAssociado.ATIVO);
                    case "COMPENSACAO DE CREDITOS" ->
                        new StatusGdash(Destino.ASSOCIADO, SituacaoAssociado.ATIVO, null, false, TAG_COMPENSACAO, null);
                    case "DESCADASTRAR" ->
                        new StatusGdash(Destino.ASSOCIADO, SituacaoAssociado.ATIVO, null, true, null, null);
                    case "CADASTRADO", "CADASTRAR NO RATEIO" -> associado(SituacaoAssociado.CADASTRADO);
                    case "INATIVO", "UC INATIVA" -> associado(SituacaoAssociado.INATIVO);
                    case "LOCACAO" ->
                        new StatusGdash(
                                Destino.ASSOCIADO, SituacaoAssociado.ATIVO, null, false, null, ModeloComercial.LOCACAO);
                    case "BENEMERITO" -> associado(SituacaoAssociado.BENEMERITO);
                    case "EM NEGOCIACAO" -> oportunidade(OportunidadesGdash.Etapa.NEGOCIACAO);
                    case "LP NOVO" -> oportunidade(OportunidadesGdash.Etapa.OPORTUNIDADE);
                    case "PENDENTE ASSINATURA" -> oportunidade(OportunidadesGdash.Etapa.PENDENTE);
                    case "PERDIDO" -> oportunidade(OportunidadesGdash.Etapa.PERDIDO);
                    case "GERADORA" -> new StatusGdash(Destino.IGNORADO, null, null, false, null, null);
                    default -> null;
                });
    }
}

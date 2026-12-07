package br.com.emconta.notificacoes.nucleo;

import br.com.emconta.faturamento.CobrancaVencida;
import br.com.emconta.faturamento.ImportacaoFaturaComErro;
import br.com.emconta.notificacoes.TipoNotificacao;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Quem enviou um lote de faturas é avisado dos arquivos que não viraram importação. */
@Component
class AvisosDeFaturamento {

    private final Notificacoes notificacoes;

    AvisosDeFaturamento(Notificacoes notificacoes) {
        this.notificacoes = notificacoes;
    }

    @ApplicationModuleListener
    void importacaoComErro(ImportacaoFaturaComErro evento) {
        notificacoes.registrar(new Notificacoes.Nova(
                evento.autorId(),
                TipoNotificacao.IMPORTACAO_FATURA_COM_ERRO,
                "Importação de faturas com erro",
                evento.comErro() + " de " + evento.total() + " arquivos precisam de atenção",
                "LOTE_FATURAS",
                evento.loteId()));
    }

    /** Quem gerou a cobrança é avisado do vencimento sem pagamento. */
    @ApplicationModuleListener
    void cobrancaVencida(CobrancaVencida evento) {
        notificacoes.registrar(new Notificacoes.Nova(
                evento.geradaPor(),
                TipoNotificacao.COBRANCA_VENCIDA,
                "Cobrança vencida",
                evento.codigo() + " venceu sem pagamento",
                "COBRANCA",
                evento.cobrancaId()));
    }
}

package br.com.emconta.notificacoes.nucleo;

import br.com.emconta.contratos.ContratoAssinado;
import br.com.emconta.contratos.ContratoRecusado;
import br.com.emconta.notificacoes.TipoNotificacao;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Quem gerou o contrato é avisado quando todas as assinaturas terminam ou quando alguém recusa. */
@Component
class AvisosDeContratos {

    private final Notificacoes notificacoes;

    AvisosDeContratos(Notificacoes notificacoes) {
        this.notificacoes = notificacoes;
    }

    @ApplicationModuleListener
    void assinado(ContratoAssinado evento) {
        notificacoes.registrar(new Notificacoes.Nova(
                evento.criadoPor(),
                TipoNotificacao.CONTRATO_ASSINADO,
                "Contrato assinado",
                evento.documento() + " · todas as assinaturas concluídas",
                "CONTRATO",
                evento.contratoId()));
    }

    @ApplicationModuleListener
    void recusado(ContratoRecusado evento) {
        notificacoes.registrar(new Notificacoes.Nova(
                evento.criadoPor(),
                TipoNotificacao.CONTRATO_RECUSADO,
                "Contrato recusado",
                evento.documento() + " · um signatário recusou",
                "CONTRATO",
                evento.contratoId()));
    }
}

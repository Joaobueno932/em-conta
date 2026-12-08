package br.com.emconta.portal.nucleo;

import br.com.emconta.portal.NotificacaoPushCliente;
import org.springframework.stereotype.Component;

/** Implementação padrão enquanto o push não existe: não envia nada (decisão provisória M14). */
@Component
class PushDesligado implements NotificacaoPushCliente {

    @Override
    public int notificar(long associadoId, Assunto assunto, String referencia) {
        return 0;
    }
}

package br.com.emconta.notificacoes.nucleo;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.atendimento.AtendimentoTransferido;
import br.com.emconta.notificacoes.TipoNotificacao;
import java.util.List;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Exemplo ligado da estrutura de notificações: quem recebe um atendimento por transferência é avisado no sino.
 * Roda depois do commit da transferência, em transação própria; se falhar, a publicação fica no registro para
 * reenvio. Os demais eventos ficam em classes irmãs, uma por módulo de origem.
 */
@Component
class AvisosDeAtendimento {

    private final Notificacoes notificacoes;
    private final Autoria autoria;

    AvisosDeAtendimento(Notificacoes notificacoes, Autoria autoria) {
        this.notificacoes = notificacoes;
        this.autoria = autoria;
    }

    @ApplicationModuleListener
    void transferido(AtendimentoTransferido evento) {
        String autor = autoria.nomes(List.of(evento.autorId())).getOrDefault(evento.autorId(), "Alguém da equipe");
        String contato = evento.contato() == null ? "um contato" : evento.contato();
        notificacoes.registrar(new Notificacoes.Nova(
                evento.destinoId(),
                TipoNotificacao.ATENDIMENTO_TRANSFERIDO,
                "Atendimento transferido para você",
                contato + " · transferido por " + autor,
                "ATENDIMENTO",
                evento.atendimentoId()));
    }
}

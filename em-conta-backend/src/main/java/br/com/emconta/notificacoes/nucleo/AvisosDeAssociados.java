package br.com.emconta.notificacoes.nucleo;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.NotaRegistrada;
import br.com.emconta.notificacoes.TipoNotificacao;
import java.util.List;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Quem é mencionado numa nota de associado é avisado (obrigatório; não desliga). O texto da nota não vai junto. */
@Component
class AvisosDeAssociados {

    private final Notificacoes notificacoes;
    private final Autoria autoria;

    AvisosDeAssociados(Notificacoes notificacoes, Autoria autoria) {
        this.notificacoes = notificacoes;
        this.autoria = autoria;
    }

    @ApplicationModuleListener
    void notaRegistrada(NotaRegistrada evento) {
        String autor = autoria.nomes(List.of(evento.autorId())).getOrDefault(evento.autorId(), "Alguém da equipe");
        for (long mencionado : evento.mencionados()) {
            notificacoes.registrar(new Notificacoes.Nova(
                    mencionado,
                    TipoNotificacao.MENCAO_EM_NOTA,
                    autor + " mencionou você numa nota",
                    evento.associado(),
                    "ASSOCIADO",
                    evento.associadoId()));
        }
    }
}

package br.com.emconta.notificacoes.nucleo;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.faturamento.AvisoInadimplencia;
import br.com.emconta.notificacoes.TipoNotificacao;
import java.util.List;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Avisos dos casos de inadimplência: vão ao responsável do caso ou, sem responsável, a quem tem
 * {@code inadimplencia:tratar}. A notificação abre o caso (referência CASO_INADIMPLENCIA).
 */
@Component
class AvisosDeInadimplencia {

    private static final String TRATAR = "inadimplencia:tratar";

    private final Notificacoes notificacoes;
    private final Autoria autoria;

    AvisosDeInadimplencia(Notificacoes notificacoes, Autoria autoria) {
        this.notificacoes = notificacoes;
        this.autoria = autoria;
    }

    @ApplicationModuleListener
    void aviso(AvisoInadimplencia evento) {
        TipoNotificacao tipo = switch (evento.tipo()) {
            case PROMESSA_VENCIDA -> TipoNotificacao.INADIMPLENCIA_PROMESSA_VENCIDA;
            case PARCELA_VENCIDA -> TipoNotificacao.INADIMPLENCIA_PARCELA_VENCIDA;
            case ATRASADO_NA_REGUA -> TipoNotificacao.INADIMPLENCIA_ATRASADO_NA_REGUA;
            case RETIRADA_PRAZO, RETIRADA_VENCIDA -> TipoNotificacao.INADIMPLENCIA_RETIRADA_PRAZO;
        };
        String titulo = switch (evento.tipo()) {
            case PROMESSA_VENCIDA -> "Promessa de pagamento vencida";
            case PARCELA_VENCIDA -> "Parcela do acordo vencida";
            case ATRASADO_NA_REGUA -> "Caso atrasado na régua";
            case RETIRADA_PRAZO -> "Retirada de protesto/negativação vence em 1 dia útil";
            case RETIRADA_VENCIDA -> "Retirada de protesto/negativação vencida";
        };
        List<Long> destinatarios = evento.responsavelId() != null
                ? List.of(evento.responsavelId())
                : autoria.ativosComPermissao(TRATAR).stream()
                        .map(Autoria.UsuarioResumo::id)
                        .toList();
        for (long usuario : destinatarios) {
            notificacoes.registrar(new Notificacoes.Nova(
                    usuario,
                    tipo,
                    titulo,
                    evento.associadoNome() + " · " + evento.detalhe(),
                    "CASO_INADIMPLENCIA",
                    evento.casoId()));
        }
    }
}

package br.com.emconta.faturamento.inadimplencia;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sincronização periódica do quadro de inadimplência (a cada {@code emconta.inadimplencia.sincronizacao-intervalo},
 * padrão 30 min): entrada de quem passou a ter cobrança vencida, D atualizado e saída como "Regularizado". Pega as
 * baixas da conciliação, as baixas manuais e as reimportações do GDASH sem depender de cada uma avisar.
 */
@Component
class SincronizacaoInadimplencia {

    private static final Logger log = LoggerFactory.getLogger(SincronizacaoInadimplencia.class);

    private final Inadimplencia inadimplencia;
    private final AvisosInadimplencia avisos;

    SincronizacaoInadimplencia(Inadimplencia inadimplencia, AvisosInadimplencia avisos) {
        this.inadimplencia = inadimplencia;
        this.avisos = avisos;
    }

    @Scheduled(initialDelayString = "PT5M", fixedDelayString = "${emconta.inadimplencia.sincronizacao-intervalo:PT30M}")
    void agendada() {
        try {
            Inadimplencia.Sincronizacao s = inadimplencia.sincronizar();
            avisos.verificar();
            if (s.abertos() + s.regularizados() > 0) {
                log.info(
                        "Inadimplência sincronizada: {} casos abertos, {} regularizados",
                        s.abertos(),
                        s.regularizados());
            }
        } catch (RuntimeException e) {
            log.warn("Sincronização da inadimplência falhou ({})", e.getClass().getSimpleName());
        }
    }
}

package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.faturamento.cobrancas.Cobrancas.Cobranca;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Situacao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Consulta periódica (a cada {@code emconta.cobrancas.consulta-intervalo}, padrão 10 min) das cobranças em aberto
 * na Solução 360. É o caminho principal de retorno enquanto o webhook da Devex não tem payload definido: leva
 * adiante as em processamento (inclusive as de emissão incerta) e concilia as registradas.
 */
@Component
public class ConsultaPeriodicaCobrancas {

    private static final Logger log = LoggerFactory.getLogger(ConsultaPeriodicaCobrancas.class);

    private final RegistroCobrancas registro;
    private final EmissaoCobrancas emissao;
    private final ConciliacaoCobrancas conciliacao;

    ConsultaPeriodicaCobrancas(RegistroCobrancas registro, EmissaoCobrancas emissao, ConciliacaoCobrancas conciliacao) {
        this.registro = registro;
        this.emissao = emissao;
        this.conciliacao = conciliacao;
    }

    @Scheduled(initialDelayString = "PT3M", fixedDelayString = "${emconta.cobrancas.consulta-intervalo:PT10M}")
    void agendada() {
        int consultadas = consultar();
        if (consultadas > 0) {
            log.info("Cobranças consultadas na Solução 360: {}", consultadas);
        }
    }

    /** Uma rodada; devolve quantas cobranças foram consultadas. */
    public int consultar() {
        int total = 0;
        for (Long id : registro.acompanhadas()) {
            Cobranca c = registro.obter(id).orElse(null);
            if (c == null) {
                continue;
            }
            try {
                if (c.situacao() == Situacao.PROCESSANDO && c.boletoIdExterno() == null) {
                    emissao.enviar(id, null);
                } else {
                    conciliacao.tentarConciliar(id);
                }
                total++;
            } catch (RuntimeException e) {
                log.warn(
                        "Cobrança {}: consulta periódica falhou ({})",
                        id,
                        e.getClass().getSimpleName());
            }
        }
        return total;
    }
}

package br.com.emconta.contratos.assinatura;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Adaptador falso: não envia nada para fora; guarda o que seria enviado (para os testes e a homologação) e deixa a
 * API simular o retorno. Ativo enquanto {@code emconta.assinatura.provedor} não aponta um provedor real.
 */
@Component
@ConditionalOnProperty(name = "emconta.assinatura.provedor", havingValue = "falso", matchIfMissing = true)
public class AssinaturaFalsa implements AssinaturaEletronica {

    public record Chamada(String tipo, String envelope, Long signatarioId) {}

    private final List<Chamada> chamadas = new CopyOnWriteArrayList<>();
    private final AtomicBoolean falharProximo = new AtomicBoolean();

    @Override
    public String enviar(String envelope, Pedido pedido) {
        if (falharProximo.getAndSet(false)) {
            throw new Falha("O sistema de assinatura não respondeu.");
        }
        String usado = envelope != null ? envelope : "falso-" + UUID.randomUUID();
        chamadas.add(new Chamada("ENVIO", usado, pedido.signatarioId()));
        return usado;
    }

    @Override
    public void lembrar(String envelope, long signatarioId) {
        chamadas.add(new Chamada("LEMBRETE", envelope, signatarioId));
    }

    @Override
    public void cancelar(String envelope) {
        chamadas.add(new Chamada("CANCELAMENTO", envelope, null));
    }

    @Override
    public boolean simulacao() {
        return true;
    }

    /** O próximo envio falha (para testar o rascunho mantido). */
    public void falharProximoEnvio() {
        falharProximo.set(true);
    }

    public List<Chamada> chamadas() {
        return List.copyOf(chamadas);
    }
}

package br.com.emconta.integracoes;

import java.util.List;

/**
 * Falha numa chamada à Solução 360. A mensagem é para quem opera: nunca leva credenciais, tokens, documentos nem
 * o corpo da resposta, só as notificações de negócio que a Solução 360 devolveu.
 */
public class FalhaS360 extends RuntimeException {

    public enum Tipo {
        /** Faltam valores de configuração; nada foi chamado. */
        NAO_CONFIGURADO,
        /** A Solução 360 recusou o pedido (4xx ou envelope com {@code isSuccess = false}). Nada foi feito. */
        RECUSADA,
        /** Leitura sem resposta depois da nova tentativa, ou 5xx numa leitura. */
        INDISPONIVEL,
        /**
         * Escrita sem resposta (tempo esgotado, rede ou 5xx): pode ter sido feita. Conferir antes de repetir.
         */
        INCERTA
    }

    private final Tipo tipo;
    private final List<String> notificacoes;

    public FalhaS360(Tipo tipo, String mensagem, List<String> notificacoes) {
        super(mensagem);
        this.tipo = tipo;
        this.notificacoes = notificacoes == null ? List.of() : List.copyOf(notificacoes);
    }

    public Tipo tipo() {
        return tipo;
    }

    public List<String> notificacoes() {
        return notificacoes;
    }

    /** Mensagem com as notificações, cortada para caber no histórico. */
    public String resumo() {
        String texto = notificacoes.isEmpty() ? getMessage() : getMessage() + ": " + String.join("; ", notificacoes);
        return texto.length() <= 480 ? texto : texto.substring(0, 479) + "…";
    }
}

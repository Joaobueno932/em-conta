package br.com.emconta.portal;

/**
 * Notificação push ao cliente (app nativo ou PWA). Só a interface existe nesta etapa (decisão provisória M14): a
 * plataforma não está definida (RN-APP-07), então não há registro de dispositivo nem provedor (FCM, APNs, Web
 * Push). A implementação padrão não envia nada. O desenho previsto está em {@code docs/api-cliente.md}: tabela de
 * dispositivos por conta (token do provedor, plataforma, último uso, revogação no logout) e envio assíncrono a
 * partir dos eventos já publicados (cobrança disponibilizada, resposta no chamado, contrato para assinar).
 */
public interface NotificacaoPushCliente {

    /** Assunto da notificação: decide o texto e a tela de destino no app. */
    enum Assunto {
        COBRANCA_DISPONIBILIZADA,
        CHAMADO_RESPONDIDO,
        CONTRATO_PARA_ASSINAR
    }

    /**
     * Pede o envio às pessoas com acesso ao associado. Nunca leva dado pessoal no conteúdo, só o assunto e a
     * referência (o app busca o resto pela API autenticada).
     *
     * @return quantos dispositivos receberam (0 enquanto não houver implementação)
     */
    int notificar(long associadoId, Assunto assunto, String referencia);
}

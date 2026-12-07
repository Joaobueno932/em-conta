package br.com.emconta.faturamento.cobrancas;

import java.util.Map;

/**
 * Validação da assinatura do webhook da Devex. A Devex ainda não informou o esquema; a implementação padrão
 * aceita tudo e fica registrada como desligada. Quando o esquema vier, basta outra implementação deste contrato
 * (corpo bruto + cabeçalhos).
 */
public interface ValidadorAssinaturaDevex {

    boolean ativo();

    boolean valida(byte[] corpo, Map<String, String> cabecalhos);

    /** Padrão enquanto a Devex não define a assinatura: substituir esta classe quando o esquema vier. */
    @org.springframework.stereotype.Component
    final class Desligado implements ValidadorAssinaturaDevex {

        @Override
        public boolean ativo() {
            return false;
        }

        @Override
        public boolean valida(byte[] corpo, Map<String, String> cabecalhos) {
            return true;
        }
    }
}

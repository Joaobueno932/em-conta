package br.com.emconta.portal.nucleo;

import java.time.Duration;
import java.util.Optional;

/**
 * Limite de requisições da API do cliente (por conta e por IP). A implementação atual guarda os contadores em
 * memória ({@link LimiteRequisicoesMemoria}), o que vale enquanto a API roda numa instância só. Com mais de uma
 * réplica, troca-se por uma implementação com armazenamento compartilhado (decisão provisória M14), sem mudar
 * quem chama.
 */
public interface LimiteRequisicoes {

    /** Consome uma requisição da chave. Vazio se permitida; senão, quanto esperar ({@code Retry-After}). */
    Optional<Duration> consumir(String chave, int porMinuto);
}

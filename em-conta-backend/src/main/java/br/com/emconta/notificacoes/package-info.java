/**
 * Módulo Notificações.
 *
 * <p>Notificações no sistema (o sino): cada uma é de um destinatário, com título, detalhe e o registro de origem.
 * Ler só marca a notificação; não resolve pendência nem altera o registro.
 *
 * <p>As notificações nascem de eventos de outros módulos, recebidos por ouvintes do Spring Modulith depois do commit
 * de quem publicou (com o registro JDBC das publicações: o que falhar fica para reenvio). Quais eventos geram
 * notificação ainda é decisão de negócio; o único ligado hoje é {@code AtendimentoTransferido} ("atendimento
 * transferido para você"), como exemplo da estrutura. Depende de {@code atendimento} (o evento) e de {@code acesso}
 * ({@code Autoria}).
 */
@ApplicationModule(displayName = "Notificações")
package br.com.emconta.notificacoes;

import org.springframework.modulith.ApplicationModule;

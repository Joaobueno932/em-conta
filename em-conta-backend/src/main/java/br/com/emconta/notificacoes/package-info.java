/**
 * Módulo Notificações.
 *
 * <p>Notificações no sistema (o sino): cada uma é de um destinatário, com título, detalhe e o registro de origem.
 * Ler só marca a notificação; não resolve pendência nem altera o registro.
 *
 * <p>As notificações nascem de eventos de outros módulos, recebidos por ouvintes do Spring Modulith depois do commit
 * de quem publicou (com o registro JDBC das publicações: o que falhar fica para reenvio). Os tipos estão em
 * {@link br.com.emconta.notificacoes.TipoNotificacao} (decisão provisória de 06/12/2026); ligados hoje:
 * {@code AtendimentoTransferido} e {@code NotaRegistrada} (menção). Depende de {@code atendimento} e
 * {@code associados} (os eventos) e de {@code acesso} ({@code Autoria}).
 */
@ApplicationModule(displayName = "Notificações")
package br.com.emconta.notificacoes;

import org.springframework.modulith.ApplicationModule;

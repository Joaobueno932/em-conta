/**
 * Módulo Faturamento.
 *
 * <p>Faturamento, cobranças, pagamentos e inadimplência. Nesta etapa: faturas da concessionária
 * importadas no fluxo da UC, conferidas e registradas por UC e competência (RN-FAT-02, RN-FAT-05,
 * US-FAT-02). A fatura registrada é a origem da futura cobrança Em Conta.
 *
 * <p>Depende de {@code associados} (API pública {@code UnidadesConsumidoras}), de {@code acesso}
 * ({@code Autoria}) e de {@code integracoes} ({@code ArmazenamentoObjetos}, para o arquivo original).
 *
 * <p>Regras financeiras são autoritativas aqui no backend; nenhuma fórmula de cobrança foi definida ainda.
 */
@ApplicationModule(displayName = "Faturamento")
package br.com.emconta.faturamento;

import org.springframework.modulith.ApplicationModule;

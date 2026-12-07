/**
 * Módulo Contratos.
 *
 * <p>Contratos gerados do modelo disponível de Documentos com os dados do associado, enviados para assinatura
 * eletrônica por um adaptador ({@link br.com.emconta.contratos.assinatura.AssinaturaEletronica}; nesta etapa, o
 * falso), em ordem (associado, depois a Em Conta), com lembretes e cancelamento. Publica {@link ContratoAssinado} e
 * {@link ContratoRecusado}. Depende de {@code associados}, {@code documentos}, {@code configuracoes},
 * {@code integracoes} (armazenamento) e {@code acesso}.
 */
@ApplicationModule(displayName = "Contratos")
package br.com.emconta.contratos;

import org.springframework.modulith.ApplicationModule;

/**
 * Módulo Integrações.
 *
 * <p>Adaptadores para fornecedores externos: Devex (boleto/Pix e assinatura eletrônica)
 * e Meta (WhatsApp).
 *
 * <p>Solução 360 (Devex) por {@code PagamentosS360}, com adaptador falso (padrão) e HTTP; credenciais só no
 * ambiente. Assinatura eletrônica ainda com adaptador falso, em {@code contratos}.
 */
@ApplicationModule(displayName = "Integrações")
package br.com.emconta.integracoes;

import org.springframework.modulith.ApplicationModule;

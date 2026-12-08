/**
 * Módulo Portal do cliente (M14; RN-APP-01 a 08).
 *
 * <p>API do cliente em {@code /api/v1/cliente/**}, separada da API interna: contas de pessoa (login por e-mail ou
 * CPF), acesso a um ou mais associados, token de acesso curto (JWT HS256 com rotação de chave) e refresh token
 * rotativo e revogável, sem sessão nem cookie, para funcionar igual em PWA e em app nativo (a plataforma não está
 * definida, RN-APP-07). Convite pelo administrador ou pelo representante, autocadastro com código enviado só ao
 * contato já cadastrado, aceite dos termos (LGPD), limite de tentativas e de requisições, trilha por pessoa.
 *
 * <p>Os dados vêm das APIs públicas dos outros módulos, sempre filtrados pelo associado ativo do token: o cliente
 * só vê o que é dele (RN-APP-01), e um id de outro associado responde 404, igual a um inexistente.
 */
@ApplicationModule(displayName = "Portal do cliente")
package br.com.emconta.portal;

import org.springframework.modulith.ApplicationModule;

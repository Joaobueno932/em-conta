/**
 * Módulo Documentos.
 *
 * <p>Modelos de documento (contrato e termo de adesão, aditivos e termo de cancelamento — RN-CON-07/08), com
 * versões: um rascunho em edição e no máximo uma versão disponível; as anteriores ficam preservadas. O texto é uma
 * lista de blocos (título, parágrafo com campos {@code {{chave}}} e a tabela repetível de UCs). O catálogo de campos
 * fica no código ({@link br.com.emconta.documentos.CampoDocumento}); a prévia gera um PDF com dados de exemplo
 * (OpenHTMLtoPDF). Os textos oficiais são cadastrados pela Em Conta; o sistema não cria nenhum.
 *
 * <p>Gerar o documento de um contrato real (preencher os campos com o cadastro) fica para o módulo de contratos.
 * Depende de {@code acesso} ({@code Autoria}).
 */
@ApplicationModule(displayName = "Documentos")
package br.com.emconta.documentos;

import org.springframework.modulith.ApplicationModule;

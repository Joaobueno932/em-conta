/**
 * Módulo Importação.
 *
 * <p>Comando de linha de comando que importa clientes e cobranças do GDASH (perfil {@code importar-gdash}) e o modelo
 * comercial em lote por planilha. Não grava nada por conta própria: lê as planilhas, normaliza e chama as APIs públicas
 * de {@code associados}, {@code comercial}, {@code faturamento}, {@code usinas} e {@code acesso}, que aplicam as
 * validações, o histórico e as pendências do sistema. Simulação é o padrão; gravar exige flag explícita. Ver
 * docs/importacao-gdash.md.
 */
@ApplicationModule(displayName = "Importação")
package br.com.emconta.importacao;

import org.springframework.modulith.ApplicationModule;

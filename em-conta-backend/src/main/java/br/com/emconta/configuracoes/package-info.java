/**
 * Módulo Configurações.
 *
 * <p>Dados da empresa, parâmetros do sistema (US-POR-05) e a auditoria das alterações de configuração (US-POR-04),
 * somente leitura. Cada alteração guarda autor, instante, valor anterior e novo; os parâmetros exigem
 * justificativa.
 *
 * <p>API pública: {@link br.com.emconta.configuracoes.ParametroSistema} (o catálogo),
 * {@link br.com.emconta.configuracoes.ParametrosSistema} (valor vigente de cada parâmetro) e
 * {@link br.com.emconta.configuracoes.CalendarioDiasUteis} (dias úteis pela tabela de feriados), para os módulos que
 * forem usá-los. Depende de {@code acesso} ({@code Autoria}).
 */
@ApplicationModule(displayName = "Configurações")
package br.com.emconta.configuracoes;

import org.springframework.modulith.ApplicationModule;

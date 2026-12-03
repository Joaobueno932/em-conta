package br.com.emconta.faturamento.faturas;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Limites técnicos da importação de faturas (provisórios: os limites oficiais de importação ainda não
 * foram definidos). O teto do multipart ({@code spring.servlet.multipart}) precisa continuar acima de
 * {@code limiteArquivo}.
 *
 * @param limiteArquivo tamanho máximo do PDF
 * @param maximoPaginas páginas acima das quais o PDF é recusado sem ser lido
 */
@ConfigurationProperties("emconta.faturamento.faturas")
public record FaturasProperties(
        @DefaultValue("10MB") DataSize limiteArquivo,
        @DefaultValue("20") int maximoPaginas) {}

package br.com.emconta.usinas.cadastro;

import java.math.BigDecimal;
import java.util.List;

/**
 * Complemento cadastral da usina (UL-01, UV-01, UI-01), antes da validação: responsável interno (usuário ativo),
 * coordenadas em graus decimais, dados técnicos, disponibilidade para novos vínculos, tags e a estimativa de
 * geração por mês do ano. Todos opcionais; {@code recebeNovosClientes} ausente vale {@code true}. Na edição o
 * complemento substitui o anterior por inteiro.
 */
public record ComplementoUsina(
        Long responsavelId,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal potenciaKwp,
        String marcaInversores,
        Integer quantidadeInversores,
        Boolean recebeNovosClientes,
        List<String> tags,
        List<EnergiaMes> estimativaMensal) {

    public static final ComplementoUsina VAZIO =
            new ComplementoUsina(null, null, null, null, null, null, null, List.of(), List.of());

    /** Energia estimada de um mês do ano (1 a 12), em kWh. */
    public record EnergiaMes(Integer mes, BigDecimal energiaKwh) {}
}

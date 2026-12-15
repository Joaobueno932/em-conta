package br.com.emconta.configuracoes;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

/**
 * Classificação tarifária de uma unidade consumidora, a mesma do simulador de economia (B1 a B4 e MT). Define a tarifa
 * sem tributos que a cobrança usa: B4 tem tarifa própria; as demais usam a de baixa tensão.
 */
public enum ClassificacaoTarifaria {
    B1("B1 — Residencial"),
    B2("B2 — Rural"),
    B3("B3 — Demais classes"),
    B4("B4 — Iluminação pública"),
    MT("MT — Média tensão");

    private final String rotulo;

    ClassificacaoTarifaria(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }

    /**
     * Lê o texto de uma planilha ou fatura: aceita o código ("B1", "b 1", "MT") seguido de qualquer descrição
     * ("B1 Residencial", "B3 - Comercial") e "Média tensão". Subgrupos do grupo A (A1 a A4, AS) não são convertidos:
     * ficam vazios, como qualquer outro texto.
     */
    public static Optional<ClassificacaoTarifaria> ler(String texto) {
        if (texto == null) {
            return Optional.empty();
        }
        String t = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .strip()
                .toUpperCase(Locale.ROOT);
        if (t.isEmpty()) {
            return Optional.empty();
        }
        if (t.startsWith("MEDIA TENSAO") || t.matches("MT\\b.*")) {
            return Optional.of(MT);
        }
        String compacto = t.replace(" ", "");
        if (compacto.length() >= 2 && compacto.charAt(0) == 'B' && "1234".indexOf(compacto.charAt(1)) >= 0) {
            boolean fim = compacto.length() == 2 || !Character.isDigit(compacto.charAt(2));
            if (fim) {
                return Optional.of(valueOf("B" + compacto.charAt(1)));
            }
        }
        return Optional.empty();
    }
}

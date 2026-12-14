package br.com.emconta.documentos.nucleo;

import br.com.emconta.documentos.CampoDocumento;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * Versão em texto simples de um modelo, para e-mail: o primeiro título vira o assunto (sem título, o nome do modelo);
 * os demais títulos e os parágrafos viram o corpo, separados por linha em branco; a tabela de UCs vira uma linha por
 * UC com as colunas separadas por " · ". Campo sem valor sai como "—".
 */
public final class TextoDocumento {

    public record Texto(String assunto, String corpo) {}

    private TextoDocumento() {}

    public static Texto texto(
            String nomeModelo, List<Bloco> blocos, Map<String, String> valores, List<Map<String, String>> ucs) {
        String assunto = null;
        List<String> partes = new ArrayList<>();
        for (Bloco b : blocos) {
            switch (b.tipo()) {
                case TITULO -> {
                    String t = preencher(b.texto(), valores);
                    if (assunto == null) {
                        assunto = t;
                    } else {
                        partes.add(t);
                    }
                }
                case PARAGRAFO -> partes.add(preencher(b.texto(), valores));
                case UCS -> {
                    List<String> linhas = new ArrayList<>();
                    for (Map<String, String> uc : ucs == null ? List.<Map<String, String>>of() : ucs) {
                        List<String> celulas = new ArrayList<>();
                        for (String coluna : b.colunas()) {
                            String v = uc.getOrDefault(coluna, valores.get(coluna));
                            celulas.add(v == null || v.isBlank() ? "—" : v);
                        }
                        linhas.add("- " + String.join(" · ", celulas));
                    }
                    if (!linhas.isEmpty()) {
                        partes.add(String.join("\n", linhas));
                    }
                }
            }
        }
        String a = assunto == null || assunto.isBlank() ? nomeModelo : assunto;
        // Assunto numa linha só (sem quebra que vire cabeçalho extra).
        return new Texto(a.replaceAll("[\\r\\n]+", " ").strip(), String.join("\n\n", partes));
    }

    private static String preencher(String texto, Map<String, String> valores) {
        Matcher m = Bloco.CAMPO.matcher(texto == null ? "" : texto);
        StringBuilder saida = new StringBuilder();
        while (m.find()) {
            String valor = CampoDocumento.porChave(m.group(1))
                    .map(c -> valores.getOrDefault(c.chave(), "—"))
                    .orElse("—");
            m.appendReplacement(saida, Matcher.quoteReplacement(valor == null ? "—" : valor));
        }
        m.appendTail(saida);
        return saida.toString().strip();
    }
}

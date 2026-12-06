package br.com.emconta.documentos.nucleo;

import br.com.emconta.documentos.CampoDocumento;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.regex.Matcher;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Prévia em PDF de um modelo, com os dados de exemplo do catálogo (fictícios) e três UCs de exemplo. Todo texto é
 * escapado antes de virar HTML; o modelo não aceita marcação. Campo desconhecido aparece como
 * "[campo não reconhecido: chave]". A prévia não gera contrato nem é guardada.
 */
@Component
public class PreviaDocumento {

    private static final List<List<String>> UCS_EXEMPLO = List.of(
            List.of("6***8840", "Rua das Acácias, 120 · Campo Grande/MS", "410 kWh"),
            List.of("6***8851", "Rua das Acácias, 122 · Campo Grande/MS", "238 kWh"),
            List.of("6***9102", "Av. Afonso Pena, 900 · Campo Grande/MS", "512 kWh"));

    public byte[] pdf(String titulo, List<Bloco> blocos) {
        String html = html(titulo, blocos);
        try (ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withHtmlContent(html, null);
            builder.toStream(saida);
            builder.run();
            return saida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String html(String titulo, List<Bloco> blocos) {
        StringBuilder corpo = new StringBuilder();
        corpo.append("<h1>").append(escapar(titulo)).append("</h1>");
        corpo.append("<p class=\"aviso\">Prévia com dados de exemplo. Não é um contrato.</p>");
        for (Bloco b : blocos) {
            switch (b.tipo()) {
                case TITULO -> corpo.append("<h2>").append(preencher(b.texto())).append("</h2>");
                case PARAGRAFO ->
                    corpo.append("<p>").append(preencher(b.texto())).append("</p>");
                case UCS -> corpo.append(tabela(b.colunas()));
            }
        }
        return "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"/><style>"
                + "@page { size: A4; margin: 2cm; }"
                + "body { font-family: sans-serif; font-size: 11pt; line-height: 1.45; }"
                + "h1 { font-size: 16pt; } h2 { font-size: 12pt; margin-top: 14pt; }"
                + ".aviso { color: #777; font-size: 9pt; } .desconhecido { color: #b00; }"
                + "table { width: 100%; border-collapse: collapse; } th, td { border: 1px solid #999; padding: 4pt; }"
                + "</style></head><body>" + corpo + "</body></html>";
    }

    /** Só os caracteres de marcação (&lt; &gt; &amp; aspas): acentos ficam em UTF-8, que o XHTML aceita. */
    private static String escapar(String texto) {
        return HtmlUtils.htmlEscape(texto, "UTF-8");
    }

    private static String preencher(String texto) {
        String escapado = escapar(texto);
        Matcher m = Bloco.CAMPO.matcher(escapado);
        StringBuilder saida = new StringBuilder();
        while (m.find()) {
            String chave = m.group(1);
            String valor = CampoDocumento.porChave(chave)
                    .map(c -> escapar(c.exemplo()))
                    .orElse("<span class=\"desconhecido\">[campo não reconhecido: " + chave + "]</span>");
            m.appendReplacement(saida, Matcher.quoteReplacement(valor));
        }
        m.appendTail(saida);
        return saida.toString();
    }

    private static String tabela(List<String> colunas) {
        StringBuilder t = new StringBuilder("<table><thead><tr>");
        for (String coluna : colunas) {
            String rotulo =
                    CampoDocumento.porChave(coluna).map(CampoDocumento::rotulo).orElse(coluna);
            t.append("<th>").append(escapar(rotulo)).append("</th>");
        }
        t.append("</tr></thead><tbody>");
        for (List<String> uc : UCS_EXEMPLO) {
            t.append("<tr>");
            for (String coluna : colunas) {
                String valor = switch (coluna) {
                    case "uc_numero" -> uc.get(0);
                    case "uc_endereco" -> uc.get(1);
                    case "uc_consumo" -> uc.get(2);
                    default ->
                        CampoDocumento.porChave(coluna)
                                .map(CampoDocumento::exemplo)
                                .orElse("—");
                };
                t.append("<td>").append(escapar(valor)).append("</td>");
            }
            t.append("</tr>");
        }
        return t.append("</tbody></table>").toString();
    }
}

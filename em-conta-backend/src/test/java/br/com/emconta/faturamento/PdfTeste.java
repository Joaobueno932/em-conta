package br.com.emconta.faturamento;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/**
 * PDFs para os testes, gerados com o PDFBox.
 *
 * <ul>
 *   <li>{@link #faturaEnergisa}: réplica anonimizada da camada de texto da fatura DANF3E da Energisa MS
 *       (recurso {@value #REPLICA}), com cada segmento na posição e no tamanho do exemplo real e os dados
 *       pessoais trocados por fictícios. Não tem as imagens do original (logotipo, QR, rótulos das caixas).
 *   <li>{@link #comTexto} e afins: documentos sintéticos fora de qualquer layout, só com um aviso de teste e
 *       as linhas pedidas.
 * </ul>
 *
 * Para "o mesmo arquivo", o teste reenvia os mesmos bytes; para "outro arquivo", muda alguma linha.
 */
public final class PdfTeste {

    private PdfTeste() {}

    public static final String AVISO = "Documento de teste do Em Conta - nao reproduz o layout da concessionaria";

    static final String REPLICA = "/faturamento/energisa-ms-danf3e-b1.tsv";

    /** Número da UC impresso na réplica quando o teste não escolhe outro. */
    public static final String UC_PADRAO = "1.234.567.890-12";

    private static final Map<String, String> PADRAO =
            Map.of("{UC}", UC_PADRAO, "{CODIGO}", "0000000000-0", "{VENC_BOLETO}", "03/11/2026", "{TOTAL}", "191,93");

    /** Réplica com o número informado no campo "Número da UC". */
    public static byte[] faturaEnergisa(String numeroUc) {
        return faturaEnergisa(Map.of("{UC}", numeroUc));
    }

    /**
     * Réplica com {@code trocas} aplicadas ao texto de cada segmento (marcadores ou textos inteiros, ex.:
     * {@code "Outubro / 2026"}) e segmentos {@code extras} no formato do recurso (página, x, y, tamanho,
     * texto, separados por tabulação).
     */
    public static byte[] faturaEnergisa(Map<String, String> trocas, String... extras) {
        Map<String, String> todas = new LinkedHashMap<>(PADRAO);
        todas.putAll(trocas);
        List<String[]> segmentos = new ArrayList<>();
        for (String linha : replica()) {
            segmentos.add(linha.split("\t", 5));
        }
        for (String extra : extras) {
            segmentos.add(extra.split("\t", 5));
        }
        try (PDDocument documento = new PDDocument()) {
            PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDRectangle a4 = new PDRectangle(594.72f, 841.68f);
            List<PDPage> paginas = List.of(new PDPage(a4), new PDPage(a4));
            paginas.forEach(documento::addPage);
            for (int p = 0; p < paginas.size(); p++) {
                try (PDPageContentStream conteudo = new PDPageContentStream(documento, paginas.get(p))) {
                    for (String[] s : segmentos) {
                        if (Integer.parseInt(s[0]) != p + 1) {
                            continue;
                        }
                        String texto = s[4];
                        for (Map.Entry<String, String> troca : todas.entrySet()) {
                            texto = texto.replace(troca.getKey(), troca.getValue());
                        }
                        conteudo.beginText();
                        conteudo.setFont(fonte, Float.parseFloat(s[3]));
                        conteudo.newLineAtOffset(Float.parseFloat(s[1]), a4.getHeight() - Float.parseFloat(s[2]));
                        conteudo.showText(codificavel(fonte, texto));
                        conteudo.endText();
                    }
                }
            }
            return salvar(documento);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> replica() {
        try (InputStream entrada = PdfTeste.class.getResourceAsStream(REPLICA)) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .filter(l -> !l.isBlank() && !l.startsWith("#"))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A Helvetica padrão (WinAnsi) não tem todos os caracteres; os que faltam viram "?". */
    private static String codificavel(PDType1Font fonte, String texto) {
        StringBuilder saida = new StringBuilder();
        texto.codePoints().forEach(c -> {
            String caractere = new String(Character.toChars(c));
            try {
                fonte.encode(caractere);
                saida.append(caractere);
            } catch (IOException | IllegalArgumentException e) {
                saida.append('?');
            }
        });
        return saida.toString();
    }

    public static byte[] comTexto(String... linhas) {
        return gerar(1, List.of(linhas), null);
    }

    public static byte[] comPaginas(int paginas, String... linhas) {
        return gerar(paginas, List.of(linhas), null);
    }

    /** PDF que exige senha para abrir. */
    public static byte[] protegido(String... linhas) {
        return gerar(1, List.of(linhas), "senha-de-abertura");
    }

    /** Página só com um retângulo desenhado: sem camada de texto, como uma digitalização. */
    public static byte[] semTexto() {
        try (PDDocument documento = new PDDocument()) {
            PDPage pagina = new PDPage();
            documento.addPage(pagina);
            try (PDPageContentStream conteudo = new PDPageContentStream(documento, pagina)) {
                conteudo.addRect(50, 50, 400, 600);
                conteudo.fill();
            }
            return salvar(documento);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] gerar(int paginas, List<String> linhas, String senha) {
        try (PDDocument documento = new PDDocument()) {
            PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (int p = 0; p < paginas; p++) {
                PDPage pagina = new PDPage();
                documento.addPage(pagina);
                try (PDPageContentStream conteudo = new PDPageContentStream(documento, pagina)) {
                    conteudo.beginText();
                    conteudo.setFont(fonte, 11);
                    conteudo.newLineAtOffset(50, 720);
                    conteudo.showText(AVISO);
                    for (String linha : linhas) {
                        conteudo.newLineAtOffset(0, -16);
                        conteudo.showText(linha);
                    }
                    conteudo.endText();
                }
            }
            if (senha != null) {
                StandardProtectionPolicy politica =
                        new StandardProtectionPolicy("senha-do-dono", senha, new AccessPermission());
                politica.setEncryptionKeyLength(128);
                documento.protect(politica);
            }
            return salvar(documento);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] salvar(PDDocument documento) throws IOException {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        documento.save(saida);
        return saida.toByteArray();
    }
}

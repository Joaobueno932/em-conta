package br.com.emconta.faturamento.faturas;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Leitura do PDF enviado como fatura: estrutura (PDFBox, sem renderizar), número de páginas e camada de
 * texto em segmentos posicionados, para a extração por layout ({@link LayoutEnergisaMs}). O texto só
 * existe em memória durante a leitura; nada do conteúdo é gravado nem registrado em log.
 */
final class LeituraPdf {

    private LeituraPdf() {}

    /** Caracteres não brancos abaixo dos quais o PDF é tratado como imagem (sem texto). */
    static final int MINIMO_TEXTO = 20;

    /**
     * Trecho contínuo de texto na página: {@code x} e {@code y} da linha de base em pontos, com origem no
     * canto superior esquerdo (como o PDF é visto), e o tamanho da fonte em pontos.
     */
    record Segmento(int pagina, float x, float y, float tamanho, String texto) {}

    record Resultado(int paginas, List<Segmento> segmentos) {}

    /** Arquivo recusado (motivo apresentável, sem conteúdo). */
    static final class Invalido extends Exception {
        Invalido(String motivo) {
            super(motivo);
        }
    }

    static Resultado ler(Path arquivo, int maximoPaginas) throws Invalido {
        try (PDDocument documento =
                Loader.loadPDF(arquivo.toFile(), "", null, null, IOUtils.createTempFileOnlyStreamCache())) {
            int paginas = documento.getNumberOfPages();
            if (paginas == 0) {
                throw new Invalido("O PDF não tem páginas.");
            }
            if (paginas > maximoPaginas) {
                throw new Invalido("O PDF tem mais de " + maximoPaginas + " páginas; envie só a fatura.");
            }
            List<Segmento> segmentos = segmentos(documento);
            int naoBrancos = segmentos.stream()
                    .mapToInt(s -> (int) s.texto()
                            .chars()
                            .filter(c -> !Character.isWhitespace(c))
                            .count())
                    .sum();
            if (naoBrancos < MINIMO_TEXTO) {
                throw new Invalido("O PDF não tem texto legível (por exemplo, uma imagem digitalizada)."
                        + " Envie o PDF original da concessionária.");
            }
            return new Resultado(paginas, segmentos);
        } catch (InvalidPasswordException e) {
            throw new Invalido("O PDF está protegido por senha. Envie o arquivo sem senha.");
        } catch (IOException | RuntimeException e) {
            // Estrutura corrompida ou não suportada; a causa (que pode citar o conteúdo) não é exposta.
            throw new Invalido("O arquivo não é um PDF válido.");
        }
    }

    /**
     * Segmentos na ordem de leitura por posição. A ordem do conteúdo do PDF não serve: no layout da
     * Energisa ela embaralha as caixas e cola valores vizinhos ("R$ 191,93Outubro / 2026").
     */
    private static List<Segmento> segmentos(PDDocument documento) throws IOException {
        List<Segmento> segmentos = new ArrayList<>();
        PDFTextStripper extrator = new PDFTextStripper() {
            @Override
            protected void writeString(String texto, List<TextPosition> posicoes) {
                if (posicoes.isEmpty() || texto.isBlank()) {
                    return;
                }
                TextPosition p = posicoes.getFirst();
                segmentos.add(new Segmento(
                        getCurrentPageNo(), p.getXDirAdj(), p.getYDirAdj(), p.getFontSizeInPt(), texto.strip()));
            }
        };
        extrator.setSortByPosition(true);
        extrator.getText(documento);
        return segmentos;
    }
}

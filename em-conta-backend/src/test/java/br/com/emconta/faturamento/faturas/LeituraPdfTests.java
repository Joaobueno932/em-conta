package br.com.emconta.faturamento.faturas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import br.com.emconta.faturamento.PdfTeste;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Leitura do PDF em segmentos posicionados e recusa de arquivos ilegíveis, sem banco nem armazenamento. */
class LeituraPdfTests {

    @TempDir
    Path pasta;

    @Test
    void lePaginasESegmentosNaOrdemDaPosicao() throws Exception {
        LeituraPdf.Resultado lido = LeituraPdf.ler(gravar(PdfTeste.faturaEnergisa(Map.of())), 5);
        assertThat(lido.paginas()).isEqualTo(2);
        // Segmentos separados por posição, não colados como na ordem do conteúdo do PDF.
        assertThat(lido.segmentos())
                .extracting(LeituraPdf.Segmento::texto)
                .contains("Outubro / 2026", "03/11/2026", "R$ 191,93", PdfTeste.UC_PADRAO);
        LeituraPdf.Segmento uc = lido.segmentos().stream()
                .filter(s -> s.texto().equals(PdfTeste.UC_PADRAO))
                .findFirst()
                .orElseThrow();
        assertThat(uc.pagina()).isEqualTo(1);
        assertThat(uc.x()).isCloseTo(244.1f, within(0.5f));
        assertThat(uc.y()).isCloseTo(202.6f, within(0.5f));
        assertThat(uc.tamanho()).isCloseTo(7f, within(0.1f));
    }

    @Test
    void recusaPdfSemTextoProtegidoCorrompidoOuComPaginasDemais() throws Exception {
        assertThatThrownBy(() -> LeituraPdf.ler(gravar(PdfTeste.semTexto()), 5))
                .isInstanceOf(LeituraPdf.Invalido.class)
                .hasMessageContaining("não tem texto");
        assertThatThrownBy(() -> LeituraPdf.ler(gravar(PdfTeste.protegido("UC 1")), 5))
                .isInstanceOf(LeituraPdf.Invalido.class)
                .hasMessageContaining("senha");
        assertThatThrownBy(() -> LeituraPdf.ler(gravar("%PDF-1.7\nquebrado".getBytes()), 5))
                .isInstanceOf(LeituraPdf.Invalido.class)
                .hasMessageContaining("não é um PDF válido");
        assertThatThrownBy(() -> LeituraPdf.ler(gravar(PdfTeste.comPaginas(3, "UC 1")), 2))
                .isInstanceOf(LeituraPdf.Invalido.class)
                .hasMessageContaining("mais de 2 páginas");
    }

    private Path gravar(byte[] conteudo) throws IOException {
        Path arquivo = Files.createTempFile(pasta, "pdf-", ".pdf");
        Files.write(arquivo, conteudo);
        return arquivo;
    }
}

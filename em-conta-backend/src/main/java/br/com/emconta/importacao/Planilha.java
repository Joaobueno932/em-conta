package br.com.emconta.importacao;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Leitura de uma aba de planilha .xlsx como linhas de texto, pelo cabeçalho. Os nomes de coluna são comparados sem
 * acentos, sem diferenciar maiúsculas e com espaços colapsados ("Consumo  médio" = "Consumo médio"). Datas viram
 * {@code aaaa-mm-dd}, números viram texto sem notação científica e sem zeros à direita.
 */
final class Planilha {

    /** Linha da planilha: {@code numero} como o Excel mostra (o cabeçalho é a linha 1). */
    record Linha(int numero, Map<String, String> valores) {

        /** Primeiro valor não vazio entre as colunas (aceita nomes alternativos do cabeçalho). */
        String get(String... colunas) {
            for (String coluna : colunas) {
                String valor = valores.get(Normalizacao.chave(coluna));
                if (valor != null && !valor.isBlank()) {
                    return valor.strip();
                }
            }
            return null;
        }
    }

    record Conteudo(List<String> cabecalho, List<Linha> linhas) {

        boolean tem(String coluna) {
            return cabecalho.contains(Normalizacao.chave(coluna));
        }
    }

    private Planilha() {}

    /** Lê a aba pelo nome; sem aba com esse nome, a primeira. */
    static Conteudo ler(Path arquivo, String aba) throws IOException {
        try (InputStream entrada = Files.newInputStream(arquivo)) {
            return ler(entrada, aba);
        }
    }

    static Conteudo ler(InputStream entrada, String aba) throws IOException {
        try (Workbook livro = new XSSFWorkbook(entrada)) {
            Sheet folha = aba == null ? null : livro.getSheet(aba);
            if (folha == null) {
                folha = livro.getSheetAt(0);
            }
            Row primeira = folha.getRow(folha.getFirstRowNum());
            if (primeira == null) {
                return new Conteudo(List.of(), List.of());
            }
            List<String> cabecalho = new ArrayList<>();
            for (int c = 0; c < primeira.getLastCellNum(); c++) {
                String nome = texto(primeira.getCell(c));
                cabecalho.add(nome == null ? "" : Normalizacao.chave(nome));
            }
            List<Linha> linhas = new ArrayList<>();
            for (int r = folha.getFirstRowNum() + 1; r <= folha.getLastRowNum(); r++) {
                Row linha = folha.getRow(r);
                if (linha == null) {
                    continue;
                }
                Map<String, String> valores = new LinkedHashMap<>();
                boolean vazia = true;
                for (int c = 0; c < cabecalho.size(); c++) {
                    String valor = texto(linha.getCell(c));
                    if (valor != null && !valor.isBlank()) {
                        vazia = false;
                        // Coluna repetida no cabeçalho: fica o primeiro valor preenchido.
                        valores.putIfAbsent(cabecalho.get(c), valor);
                    }
                }
                if (!vazia) {
                    linhas.add(new Linha(r + 1, valores));
                }
            }
            return new Conteudo(List.copyOf(cabecalho), linhas);
        }
    }

    private static String texto(Cell celula) {
        if (celula == null) {
            return null;
        }
        CellType tipo =
                celula.getCellType() == CellType.FORMULA ? celula.getCachedFormulaResultType() : celula.getCellType();
        return switch (tipo) {
            case STRING -> celula.getStringCellValue();
            case BOOLEAN -> String.valueOf(celula.getBooleanCellValue());
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(celula)) {
                    LocalDateTime data = celula.getLocalDateTimeCellValue();
                    yield data == null ? null : data.toLocalDate().toString();
                }
                yield BigDecimal.valueOf(celula.getNumericCellValue())
                        .stripTrailingZeros()
                        .toPlainString();
            }
            default -> null;
        };
    }
}

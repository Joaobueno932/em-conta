package br.com.emconta.importacao;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Relatório de uma execução: uma linha por ocorrência (planilha, linha, id do GDASH, resultado, motivo) e contagens. O
 * CSV vai para a pasta de saída informada (fora do repositório); no console saem só as contagens.
 */
final class Relatorio {

    enum Resultado {
        CRIADO,
        ATUALIZADO,
        SEM_MUDANCA,
        RECUSADO,
        IGNORADO,
        AVISO,
        INFO,
        /** Reimportação mudou vencimento, valor, valor pago ou situação de uma cobrança (anterior → novo). */
        MUDANCA
    }

    record Ocorrencia(String planilha, int linha, String gdashId, Resultado resultado, String motivo) {}

    private final List<Ocorrencia> ocorrencias = new ArrayList<>();
    private final Map<String, Long> contagens = new TreeMap<>();

    void registrar(String planilha, int linha, String gdashId, Resultado resultado, String motivo) {
        ocorrencias.add(new Ocorrencia(planilha, linha, gdashId, resultado, motivo));
    }

    void contar(String chave) {
        contagens.merge(chave, 1L, Long::sum);
    }

    Map<String, Long> contagens() {
        return Map.copyOf(contagens);
    }

    List<Ocorrencia> ocorrencias() {
        return List.copyOf(ocorrencias);
    }

    long quantas(Resultado resultado) {
        return ocorrencias.stream().filter(o -> o.resultado() == resultado).count();
    }

    void escreverCsv(Path arquivo) throws IOException {
        try (Writer saida = Files.newBufferedWriter(arquivo, StandardCharsets.UTF_8)) {
            // BOM: o Excel abre o UTF-8 com acentos certos.
            saida.write('﻿');
            saida.write("planilha;linha;gdash_id;resultado;motivo\r\n");
            for (Ocorrencia o : ocorrencias) {
                saida.write(String.join(
                        ";",
                        campo(o.planilha()),
                        o.linha() > 0 ? String.valueOf(o.linha()) : "",
                        campo(o.gdashId()),
                        o.resultado().name(),
                        campo(o.motivo())));
                saida.write("\r\n");
            }
        }
    }

    void escreverResumo(Path arquivo, String cabecalho) throws IOException {
        Files.writeString(arquivo, resumo(cabecalho), StandardCharsets.UTF_8);
    }

    String resumo(String cabecalho) {
        StringBuilder texto = new StringBuilder(cabecalho).append(System.lineSeparator());
        contagens.forEach((chave, valor) -> texto.append(String.format("  %-48s %8d%n", chave, valor)));
        Map<String, Long> motivos = new TreeMap<>();
        ocorrencias.stream()
                .filter(o -> o.resultado() == Resultado.RECUSADO
                        || o.resultado() == Resultado.AVISO
                        || o.resultado() == Resultado.IGNORADO
                        || o.resultado() == Resultado.MUDANCA)
                .forEach(o -> motivos.merge(
                        o.resultado() + " " + o.planilha() + ": " + tipoMotivo(o.motivo()), 1L, Long::sum));
        if (!motivos.isEmpty()) {
            texto.append(System.lineSeparator())
                    .append("Motivos (detalhe por linha no CSV):")
                    .append(System.lineSeparator());
            motivos.forEach((chave, valor) -> texto.append(String.format("  %6d  %s%n", valor, chave)));
        }
        return texto.toString();
    }

    /** Motivo sem a parte variável (o que vem depois de ":"), para agrupar no resumo. */
    private static String tipoMotivo(String motivo) {
        if (motivo == null) {
            return "";
        }
        int doisPontos = motivo.indexOf(':');
        return doisPontos < 0 ? motivo : motivo.substring(0, doisPontos);
    }

    private static String campo(String valor) {
        if (valor == null) {
            return "";
        }
        String limpo = valor.replace('\r', ' ').replace('\n', ' ');
        // Evita fórmula ao abrir no Excel.
        if (!limpo.isEmpty() && "=+-@".indexOf(limpo.charAt(0)) >= 0) {
            limpo = "'" + limpo;
        }
        return limpo.contains(";") || limpo.contains("\"") ? "\"" + limpo.replace("\"", "\"\"") + "\"" : limpo;
    }
}

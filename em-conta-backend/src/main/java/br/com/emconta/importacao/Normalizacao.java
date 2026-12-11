package br.com.emconta.importacao;

import br.com.emconta.associados.MarcaNegativacao;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** Conversões dos valores do GDASH para os do cadastro. Funções puras: testadas com amostras sintéticas. */
final class Normalizacao {

    static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");

    private static final DateTimeFormatter DIA_MES_ANO = DateTimeFormatter.ofPattern("d/M/uuuu");
    private static final List<DateTimeFormatter> DATA_HORA = List.of(
            DateTimeFormatter.ofPattern("d/M/uuuu H:mm:ss"),
            DateTimeFormatter.ofPattern("d/M/uuuu H:mm"),
            DateTimeFormatter.ofPattern("uuuu-MM-dd H:mm:ss"),
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'H:mm:ss"),
            DateTimeFormatter.ofPattern("uuuu-MM-dd H:mm"));

    private Normalizacao() {}

    /** Sem acentos, minúsculas e espaços colapsados: para comparar cabeçalhos e nomes. */
    static String chave(String texto) {
        if (texto == null) {
            return "";
        }
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }

    /** Como {@link #chave}, em maiúsculas: para comparar os valores de listas (status, origem...). */
    static String rotulo(String texto) {
        return chave(texto).toUpperCase(Locale.ROOT);
    }

    static String digitos(String texto) {
        return texto == null ? "" : texto.replaceAll("\\D", "");
    }

    static String vazioComoNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }

    // ---------------------------------------------------------------- documentos

    static boolean cpfValido(String cpf) {
        if (cpf == null || !cpf.matches("\\d{11}") || cpf.chars().distinct().count() == 1) {
            return false;
        }
        return digitoCpf(cpf, 9) == cpf.charAt(9) - '0' && digitoCpf(cpf, 10) == cpf.charAt(10) - '0';
    }

    private static int digitoCpf(String cpf, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (cpf.charAt(i) - '0') * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    static boolean cnpjValido(String cnpj) {
        if (cnpj == null || !cnpj.matches("\\d{14}") || cnpj.chars().distinct().count() == 1) {
            return false;
        }
        return digitoCnpj(cnpj, 12) == cnpj.charAt(12) - '0' && digitoCnpj(cnpj, 13) == cnpj.charAt(13) - '0';
    }

    private static int digitoCnpj(String cnpj, int tamanho) {
        int soma = 0;
        int peso = tamanho - 7;
        for (int i = 0; i < tamanho; i++) {
            soma += (cnpj.charAt(i) - '0') * peso;
            peso = peso == 2 ? 9 : peso - 1;
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    /** PF ou PJ pelo documento válido; vazio se inválido. */
    static Optional<String> tipoPessoa(String documento) {
        if (cpfValido(documento)) {
            return Optional.of("PF");
        }
        if (cnpjValido(documento)) {
            return Optional.of("PJ");
        }
        return Optional.empty();
    }

    enum FormatoUc {
        VALIDO,
        INVALIDO,
        VARIAS
    }

    /**
     * Formato do "Número do Cliente", sem adivinhar (regra de 11/12/2026): várias UCs na célula (separadas por
     * {@code *}, {@code ;}, {@code ,}, {@code |}, quebra de linha ou " e ") ou número que não seja só dígitos com
     * pontuação ({@code . - /} e espaço) vão para o relatório.
     */
    static FormatoUc formatoUc(String numero) {
        String texto = numero == null ? "" : numero.strip();
        if (VARIAS_UCS.matcher(texto).find()) {
            return FormatoUc.VARIAS;
        }
        return UC_VALIDA.matcher(texto).matches() ? FormatoUc.VALIDO : FormatoUc.INVALIDO;
    }

    private static final java.util.regex.Pattern VARIAS_UCS = java.util.regex.Pattern.compile("[*;,|\\n]|\\s+e\\s+");
    private static final java.util.regex.Pattern UC_VALIDA = java.util.regex.Pattern.compile("[0-9][0-9./ -]*");
    private static final java.util.regex.Pattern SEPARADOR_USINAS = java.util.regex.Pattern.compile("[,;/+]|\\s+e\\s+");

    /**
     * Usinas citadas na célula "Usina": separadas por {@code , ; / +} ou " e ", sem repetição (pela {@link #chave}),
     * na ordem da célula.
     */
    static List<String> usinas(String celula) {
        if (celula == null || celula.isBlank()) {
            return List.of();
        }
        java.util.LinkedHashMap<String, String> porChave = new java.util.LinkedHashMap<>();
        for (String parte : SEPARADOR_USINAS.split(celula)) {
            String nome = parte.strip();
            if (!nome.isEmpty()) {
                porChave.putIfAbsent(chave(nome), nome);
            }
        }
        return List.copyOf(porChave.values());
    }

    /** Número de UC/instalação para comparar: só letras e dígitos, sem zeros à esquerda. */
    static String chaveUc(String numero) {
        if (numero == null) {
            return "";
        }
        String limpo = numero.replaceAll("[^0-9A-Za-z]", "").toUpperCase(Locale.ROOT);
        String semZeros = limpo.replaceFirst("^0+(?=.)", "");
        return semZeros;
    }

    /** Telefone só com dígitos, sem o 55 do país. */
    static String telefone(String texto) {
        String d = digitos(texto);
        if ((d.length() == 12 || d.length() == 13) && d.startsWith("55")) {
            d = d.substring(2);
        }
        return d.isEmpty() ? null : d;
    }

    static List<String> emails(String texto) {
        List<String> emails = new ArrayList<>();
        if (texto == null) {
            return emails;
        }
        for (String parte : texto.split("[,;\\s]+")) {
            String e = parte.strip().toLowerCase(Locale.ROOT);
            if (!e.isEmpty() && !emails.contains(e)) {
                emails.add(e);
            }
        }
        return emails;
    }

    // ---------------------------------------------------------------- datas e números

    /** {@code aaaa-mm-dd} (célula de data) ou {@code dd/mm/aaaa}; vazio se não for data. */
    static Optional<LocalDate> data(String texto) {
        String t = vazioComoNulo(texto);
        if (t == null) {
            return Optional.empty();
        }
        try {
            if (t.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                return Optional.of(LocalDate.parse(t.substring(0, 10)));
            }
            if (t.matches("\\d{1,2}/\\d{1,2}/\\d{4}.*")) {
                return Optional.of(LocalDate.parse(t.split("\\s")[0], DIA_MES_ANO));
            }
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    static Optional<Instant> instante(String texto) {
        String t = vazioComoNulo(texto);
        if (t == null) {
            return Optional.empty();
        }
        for (DateTimeFormatter formato : DATA_HORA) {
            try {
                return Optional.of(LocalDateTime.parse(t, formato).atZone(FUSO).toInstant());
            } catch (DateTimeParseException e) {
                // tenta o próximo
            }
        }
        try {
            return Optional.of(Instant.parse(t));
        } catch (DateTimeParseException e) {
            return data(t).map(d -> d.atStartOfDay(FUSO).toInstant());
        }
    }

    static Optional<YearMonth> competencia(String texto) {
        String t = vazioComoNulo(texto);
        if (t == null) {
            return Optional.empty();
        }
        try {
            if (t.matches("\\d{4}-\\d{1,2}.*")) {
                String[] p = t.split("-");
                return Optional.of(YearMonth.of(
                        Integer.parseInt(p[0]), Integer.parseInt(p[1].substring(0, Math.min(2, p[1].length())))));
            }
            if (t.matches("\\d{1,2}/\\d{4}")) {
                String[] p = t.split("/");
                return Optional.of(YearMonth.of(Integer.parseInt(p[1]), Integer.parseInt(p[0])));
            }
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    /** Número com ponto decimal; aceita vírgula decimal ("1.234,56"). Vazio se não for número. */
    static Optional<BigDecimal> numero(String texto) {
        String t = vazioComoNulo(texto);
        if (t == null) {
            return Optional.empty();
        }
        t = t.replace("R$", "").replace("%", "").strip();
        if (t.contains(",")) {
            t = t.replace(".", "").replace(',', '.');
        }
        try {
            return Optional.of(new BigDecimal(t));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    // ---------------------------------------------------------------- endereço

    record Cidade(String nome, String uf) {}

    /** "Campo Grande, MS, Brasil" → (Campo Grande, MS); "Campo Grande - MS" também. */
    static Cidade cidade(String texto) {
        String t = vazioComoNulo(texto);
        if (t == null) {
            return new Cidade(null, null);
        }
        String[] partes = t.contains(",") ? t.split("\\s*,\\s*") : t.split("\\s+[-/]\\s+|/");
        String nome = vazioComoNulo(partes[0]);
        String uf = null;
        for (int i = 1; i < partes.length; i++) {
            if (partes[i].strip().matches("[A-Za-z]{2}")) {
                uf = partes[i].strip().toUpperCase(Locale.ROOT);
                break;
            }
        }
        return new Cidade(nome, uf);
    }

    /** CEP com 8 dígitos; com outro tamanho (inclusive 7) não é corrigido: vazio, e a linha vai para o relatório. */
    static Optional<String> cep(String texto) {
        String d = digitos(texto);
        return d.length() == 8 ? Optional.of(d) : Optional.empty();
    }

    // ---------------------------------------------------------------- listas

    static String genero(String texto) {
        String r = rotulo(texto);
        if (r.startsWith("FEM")) {
            return "FEMININO";
        }
        if (r.startsWith("MASC")) {
            return "MASCULINO";
        }
        if (r.startsWith("OUTRO")) {
            return "OUTRO";
        }
        return null;
    }

    static String estadoCivil(String texto) {
        String r = rotulo(texto);
        if (r.startsWith("SOLTEIR")) {
            return "SOLTEIRO";
        }
        if (r.startsWith("CASAD")) {
            return "CASADO";
        }
        if (r.startsWith("DIVORCIAD") || r.startsWith("SEPARAD")) {
            return "DIVORCIADO";
        }
        if (r.startsWith("VIUV")) {
            return "VIUVO";
        }
        if (r.startsWith("UNIAO ESTAVEL")) {
            return "UNIAO_ESTAVEL";
        }
        return null;
    }

    static String nacionalidade(String texto) {
        String r = rotulo(texto);
        if (r.startsWith("BRASILEIR")) {
            return "BRASILEIRA";
        }
        if (r.startsWith("ESTRANGEIR")) {
            return "ESTRANGEIRA";
        }
        return null;
    }

    /** Origem do contato do cadastro; o texto original fica no detalhe. */
    static String origem(String texto) {
        String r = rotulo(texto);
        if (r.isEmpty()) {
            return null;
        }
        if (r.startsWith("PROSPECCAO")) {
            return "PROSPECCAO_COMERCIAL";
        }
        if (r.startsWith("INDICACAO")) {
            return "INDICACAO";
        }
        if (r.startsWith("LP")) {
            return "LP_NOVO";
        }
        if (r.startsWith("WHATSAPP")) {
            return "WHATSAPP";
        }
        return "OUTRO";
    }

    /** "SCPC - PROTESTO - COBRANÇA JUDICIAL" → marcas; texto desconhecido fica de fora (e vai para o relatório). */
    static Set<MarcaNegativacao> negativacao(String texto, List<String> desconhecidas) {
        Set<MarcaNegativacao> marcas = EnumSet.noneOf(MarcaNegativacao.class);
        if (texto == null) {
            return marcas;
        }
        for (String parte : texto.split("\\s+-\\s+|,|;")) {
            String r = rotulo(parte);
            if (r.isEmpty()) {
                continue;
            }
            switch (r) {
                case "SCPC" -> marcas.add(MarcaNegativacao.SCPC);
                case "PROTESTO" -> marcas.add(MarcaNegativacao.PROTESTO);
                case "COBRANCA JUDICIAL" -> marcas.add(MarcaNegativacao.COBRANCA_JUDICIAL);
                default -> desconhecidas.add(parte.strip());
            }
        }
        return marcas;
    }

    // ---------------------------------------------------------------- vendedor

    record Responsavel(String nome, String email) {}

    /**
     * "Nome - email" → nome e e-mail. Vazio, "Em Conta" ou sem e-mail → vazio (cliente sem vendedor).
     */
    static Optional<Responsavel> responsavel(String texto) {
        String t = vazioComoNulo(texto);
        if (t == null || rotulo(t).equals("EM CONTA")) {
            return Optional.empty();
        }
        int separador = t.lastIndexOf(" - ");
        String nome = separador < 0 ? null : t.substring(0, separador).strip();
        String email = (separador < 0 ? t : t.substring(separador + 3)).strip().toLowerCase(Locale.ROOT);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            return Optional.empty();
        }
        if (nome == null || nome.isBlank() || rotulo(nome).equals("EM CONTA")) {
            nome = email.substring(0, email.indexOf('@'));
        }
        return Optional.of(new Responsavel(nome, email));
    }

    /** O nome do RM confere com o do responsável: um contém o outro, sem acentos e maiúsculas. */
    static boolean mesmoNome(String a, String b) {
        String x = chave(a);
        String y = chave(b);
        return !x.isEmpty() && !y.isEmpty() && (x.contains(y) || y.contains(x));
    }
}

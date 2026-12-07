package br.com.emconta.faturamento.faturas;

import br.com.emconta.faturamento.faturas.LeituraPdf.Segmento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Leitura da fatura da Energisa MS no layout DANF3E (documento auxiliar da NF3e), comprovado com um
 * exemplo real de outubro/2026 (grupo B1, residencial, compensação GD I). Os rótulos das caixas do
 * cabeçalho ("Número da UC", "REF: MÊS / ANO", "VENCIMENTO", "TOTAL A PAGAR") são imagens no PDF; por
 * isso os valores são localizados pela posição da caixa no exemplo, com tolerância, e só são aceitos no
 * formato visto nele. Sempre que o documento traz o mesmo dado em outro lugar (boleto, linha TOTAL,
 * "Leitura Anterior/Atual" da página 2, tabela do medidor), os dois precisam coincidir.
 *
 * <p>Campo ausente fica nulo; campo em formato diferente do comprovado, ou com fontes divergentes, fica
 * nulo e vai para {@link Extracao#pendencias()} com o motivo, para a conferência. Nada é deduzido além do
 * que o exemplo demonstra (ex.: separador de milhar nos valores não aparece nele e não é aceito).
 */
final class LayoutEnergisaMs {

    private LayoutEnergisaMs() {}

    /** Distância máxima, em pontos, entre a posição esperada da caixa e a do valor. */
    private static final float TOLERANCIA = 8f;

    /** Mesma linha: diferença de linha de base até 2 pt (no exemplo, rótulo e valor diferem 0,5 pt). */
    private static final float MESMA_LINHA = 2f;

    /** Número da UC como impresso no exemplo: grupos de três com ponto e dois dígitos após o hífen. */
    static final Pattern NUMERO_UC = Pattern.compile("\\d{1,3}(?:\\.\\d{3})+-\\d{2}");

    private static final Pattern REFERENCIA = Pattern.compile("(\\p{L}+) / (\\d{4})");
    private static final Pattern DATA = Pattern.compile("\\d{2}/\\d{2}/\\d{4}");
    private static final Pattern VALOR = Pattern.compile("\\d+,\\d{2}");
    private static final Pattern TOTAL_A_PAGAR = Pattern.compile("R\\$ (\\d+,\\d{2})");
    private static final Pattern INTEIRO = Pattern.compile("\\d+");

    /** Preço unitário como impresso no exemplo: seis casas decimais, sem separador de milhar. */
    private static final Pattern PRECO = Pattern.compile("\\d+,\\d{6}");

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final List<String> MESES = List.of(
            "janeiro",
            "fevereiro",
            "março",
            "abril",
            "maio",
            "junho",
            "julho",
            "agosto",
            "setembro",
            "outubro",
            "novembro",
            "dezembro");

    /**
     * Resultado da leitura. {@code numeroUc} é o valor do campo "Número da UC" como impresso; nulo quando
     * o campo não foi lido com segurança (o motivo fica em {@code pendencias}, chave {@code numeroUc}).
     */
    record Extracao(String numeroUc, DadosFatura dados, Map<String, String> pendencias) {}

    /** Vazio quando o documento não é o DANF3E da Energisa MS. */
    static Optional<Extracao> ler(List<Segmento> segmentos) {
        if (!reconhecido(segmentos)) {
            return Optional.empty();
        }
        Map<String, String> pendencias = new LinkedHashMap<>();
        Leitor l = new Leitor(segmentos, pendencias);

        String numeroUc = l.caixa("numeroUc", "Número da UC", 1, 244.1f, 202.6f, 6f, NUMERO_UC, m -> m.group());
        YearMonth competencia =
                l.caixa("competencia", "REF: MÊS / ANO", 1, 64.7f, 265.1f, 7f, REFERENCIA, LayoutEnergisaMs::mes);
        LocalDate vencimento = l.concordante(
                "vencimento",
                l.caixa("vencimento", "VENCIMENTO", 1, 160.9f, 265.2f, 7f, DATA, m -> data(m.group())),
                l.abaixoDoRotulo("VENCIMENTO", DATA).map(LayoutEnergisaMs::data).orElse(null),
                "o vencimento do cabeçalho difere do vencimento do boleto");
        BigDecimal valorConta = l.concordante(
                "valorConta",
                l.caixa("valorConta", "TOTAL A PAGAR", 1, 243.2f, 265.1f, 7f, TOTAL_A_PAGAR, m -> valor(m.group(1))),
                l.naLinhaDoRotulo(1, "TOTAL:", VALOR)
                        .map(LayoutEnergisaMs::valor)
                        .orElse(null),
                "o total a pagar do cabeçalho difere da linha TOTAL dos itens");
        LocalDate leituraInicio = l.concordante(
                "leituraInicio",
                l.caixa("leituraInicio", "Leitura Anterior", 1, 370.4f, 171.8f, 5f, DATA, m -> data(m.group())),
                l.naLinhaDoRotulo(2, "Leitura Anterior:", DATA)
                        .map(LayoutEnergisaMs::data)
                        .orElse(null),
                "a leitura anterior do cabeçalho difere da página 2");
        LocalDate leituraFim = l.concordante(
                "leituraFim",
                l.caixa("leituraFim", "Leitura Atual", 1, 419.9f, 171.8f, 5f, DATA, m -> data(m.group())),
                l.naLinhaDoRotulo(2, "Leitura Atual:", DATA)
                        .map(LayoutEnergisaMs::data)
                        .orElse(null),
                "a leitura atual do cabeçalho difere da página 2");
        BigDecimal consumo = l.concordante(
                "consumoKwh",
                l.quantidadeDoItem("consumoKwh", "Consumo em kWh"),
                l.naLinhaDoRotulo(1, "Energia ativa em kWh", INTEIRO, 285f, 315f)
                        .map(BigDecimal::new)
                        .orElse(null),
                "o consumo dos itens da fatura difere do consumo da tabela do medidor");
        BigDecimal compensada = l.quantidadeDoItem("energiaCompensadaKwh", "Energia Atv Injetada");
        BigDecimal tarifa = l.precoDoItem("tarifaKwh", "Consumo em kWh");

        DadosFatura dados = new DadosFatura(
                competencia, valorConta, vencimento, leituraInicio, leituraFim, consumo, compensada, tarifa);
        if (competencia == null) {
            pendencias.putIfAbsent("competencia", "Referência (mês/ano) não localizada na caixa do cabeçalho.");
        }
        if (valorConta == null) {
            pendencias.putIfAbsent("valorConta", "Total a pagar não localizado na caixa do cabeçalho.");
        }
        if (numeroUc == null) {
            pendencias.putIfAbsent("numeroUc", "Número da UC não localizado na caixa do cabeçalho.");
        }
        return Optional.of(new Extracao(numeroUc, dados, pendencias));
    }

    /**
     * O número do campo corresponde à UC cadastrada: iguais depois de retirar pontos e hífen (a única
     * variação de formato do exemplo). Zeros à esquerda e demais caracteres contam.
     */
    static boolean mesmaUc(String numeroNoCampo, String numeroCadastrado) {
        return semPontuacao(numeroNoCampo).equals(semPontuacao(numeroCadastrado));
    }

    private static String semPontuacao(String numero) {
        return numero.strip().toUpperCase(Locale.ROOT).replace(".", "").replace("-", "");
    }

    private static boolean reconhecido(List<Segmento> segmentos) {
        boolean titulo = false;
        boolean emitente = false;
        boolean cnpj = false;
        for (Segmento s : segmentos) {
            if (s.pagina() != 1) {
                continue;
            }
            titulo |= s.texto().contains("DANF3E - DOCUMENTO AUXILIAR DA NOTA FISCAL DE ENERGIA");
            emitente |= s.texto().contains("ENERGISA MATO GROSSO DO SUL");
            cnpj |= s.texto().contains("15.413.826/0001-50");
        }
        return titulo && emitente && cnpj;
    }

    private static YearMonth mes(Matcher m) {
        int indice = MESES.indexOf(m.group(1).toLowerCase(Locale.ROOT));
        if (indice < 0) {
            throw new FormatoInesperado();
        }
        return YearMonth.of(Integer.parseInt(m.group(2)), indice + 1);
    }

    private static LocalDate data(String texto) {
        try {
            return LocalDate.parse(texto, DIA);
        } catch (DateTimeParseException e) {
            throw new FormatoInesperado();
        }
    }

    private static BigDecimal valor(String texto) {
        return new BigDecimal(texto.replace(',', '.'));
    }

    /** Valor no formato do padrão, mas sem sentido (ex.: mês inexistente). */
    private static final class FormatoInesperado extends RuntimeException {
        FormatoInesperado() {
            super(null, null, false, false);
        }
    }

    /** Buscas sobre os segmentos, registrando as pendências encontradas. */
    private record Leitor(List<Segmento> segmentos, Map<String, String> pendencias) {

        /**
         * Valor da caixa do cabeçalho: um único segmento perto da posição do exemplo, com fonte de pelo
         * menos {@code tamanhoMinimo} (os valores das caixas são maiores que o texto ao redor).
         */
        <T> T caixa(
                String campo,
                String rotulo,
                int pagina,
                float x,
                float y,
                float tamanhoMinimo,
                Pattern formato,
                Function<Matcher, T> converter) {
            List<Segmento> achados = segmentos.stream()
                    .filter(s -> s.pagina() == pagina
                            && Math.abs(s.x() - x) <= TOLERANCIA
                            && Math.abs(s.y() - y) <= TOLERANCIA
                            && s.tamanho() >= tamanhoMinimo)
                    .toList();
            if (achados.isEmpty()) {
                return null;
            }
            if (achados.size() > 1) {
                pendencias.put(campo, "Mais de um valor na caixa \"" + rotulo + "\"; confira no documento.");
                return null;
            }
            Matcher m = formato.matcher(achados.getFirst().texto());
            if (!m.matches()) {
                pendencias.put(campo, "Formato não reconhecido na caixa \"" + rotulo + "\"; confira no documento.");
                return null;
            }
            try {
                return converter.apply(m);
            } catch (FormatoInesperado | ArithmeticException e) {
                pendencias.put(campo, "Valor inválido na caixa \"" + rotulo + "\"; confira no documento.");
                return null;
            }
        }

        /** Primeira fonte, quando a segunda não existe ou coincide; divergentes: nulo e pendência. */
        <T> T concordante(String campo, T principal, T conferencia, String motivo) {
            if (pendencias.containsKey(campo)) {
                return null;
            }
            if (principal == null) {
                return conferencia;
            }
            boolean iguais = principal instanceof BigDecimal a && conferencia instanceof BigDecimal b
                    ? a.compareTo(b) == 0
                    : Objects.equals(principal, conferencia);
            if (conferencia != null && !iguais) {
                pendencias.put(campo, "Valores divergentes: " + motivo + ". Confira no documento.");
                return null;
            }
            return principal;
        }

        /** Primeiro valor no formato à direita do rótulo, na mesma linha. */
        Optional<String> naLinhaDoRotulo(int pagina, String rotulo, Pattern formato) {
            return naLinhaDoRotulo(pagina, rotulo, formato, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);
        }

        /** Idem, só entre {@code xMinimo} e {@code xMaximo} (a coluna da tabela). */
        Optional<String> naLinhaDoRotulo(int pagina, String rotulo, Pattern formato, float xMinimo, float xMaximo) {
            List<Segmento> rotulos = segmentos.stream()
                    .filter(s -> s.pagina() == pagina && s.texto().startsWith(rotulo))
                    .toList();
            if (rotulos.size() != 1) {
                return Optional.empty();
            }
            Segmento r = rotulos.getFirst();
            String resto = r.texto().substring(rotulo.length()).strip();
            if (!resto.isEmpty()) {
                return formato.matcher(resto).matches() ? Optional.of(resto) : Optional.empty();
            }
            return segmentos.stream()
                    .filter(s -> s.pagina() == pagina
                            && s != r
                            && Math.abs(s.y() - r.y()) <= MESMA_LINHA
                            && s.x() > r.x()
                            && s.x() >= xMinimo
                            && s.x() <= xMaximo)
                    .sorted((a, b) -> Float.compare(a.x(), b.x()))
                    .map(Segmento::texto)
                    .filter(t -> formato.matcher(t).matches())
                    .findFirst();
        }

        /** Data logo abaixo do rótulo pequeno do boleto (ex.: "VENCIMENTO"), na mesma coluna. */
        Optional<String> abaixoDoRotulo(String rotulo, Pattern formato) {
            List<Segmento> rotulos = segmentos.stream()
                    .filter(s -> s.pagina() == 1 && s.texto().equals(rotulo))
                    .toList();
            if (rotulos.size() != 1) {
                return Optional.empty();
            }
            Segmento r = rotulos.getFirst();
            return segmentos.stream()
                    .filter(s -> s.pagina() == 1
                            && s.y() > r.y()
                            && s.y() - r.y() <= 10f
                            && s.x() >= r.x()
                            && s.x() - r.x() <= 120f)
                    .map(Segmento::texto)
                    .filter(t -> formato.matcher(t).matches())
                    .findFirst();
        }

        /**
         * Linhas dos itens da fatura cujo item começa com {@code item}: uma só, ou exatamente duas que se
         * distinguem só pelo componente tarifário (uma terminada em "TUSD" e outra em "TE"). Qualquer outra
         * repetição vira pendência, porque somar ou escolher não foi demonstrado. Nenhuma: lista vazia.
         */
        private List<Segmento> linhasDoItem(String campo, String item) {
            List<Segmento> linhas = segmentos.stream()
                    .filter(s -> s.pagina() == 1 && s.texto().startsWith(item))
                    .toList();
            if (linhas.size() <= 1 || separadasEmTusdETe(linhas, item)) {
                return linhas;
            }
            pendencias.put(campo, "Mais de uma linha \"" + item + "\" nos itens da fatura; confira no documento.");
            return null;
        }

        private static boolean separadasEmTusdETe(List<Segmento> linhas, String item) {
            if (linhas.size() != 2) {
                return false;
            }
            List<String> componentes = linhas.stream()
                    .map(s -> s.texto()
                            .substring(item.length())
                            .replaceFirst("^[\\s\\-–]+", "")
                            .strip()
                            .toUpperCase(Locale.ROOT))
                    .sorted()
                    .toList();
            return componentes.equals(List.of("TE", "TUSD"));
        }

        /** Único valor no formato, na linha de {@code r}, entre {@code xMinimo} e {@code xMaximo}. */
        private Optional<BigDecimal> naColuna(Segmento r, float xMinimo, float xMaximo, Pattern formato) {
            List<String> achados = segmentos.stream()
                    .filter(s -> s.pagina() == 1
                            && Math.abs(s.y() - r.y()) <= MESMA_LINHA
                            && s.x() >= xMinimo
                            && s.x() <= xMaximo)
                    .map(Segmento::texto)
                    .toList();
            if (achados.size() != 1 || !formato.matcher(achados.getFirst()).matches()) {
                return Optional.empty();
            }
            return Optional.of(valor(achados.getFirst()));
        }

        /**
         * Quantidade (coluna "Quant." dos itens da fatura) da linha cujo item começa com {@code item}. Com o
         * consumo separado em TUSD e TE, as duas quantidades medem a mesma energia: têm de ser iguais.
         */
        BigDecimal quantidadeDoItem(String campo, String item) {
            List<Segmento> linhas = linhasDoItem(campo, item);
            if (linhas == null || linhas.isEmpty()) {
                return null;
            }
            BigDecimal quantidade = null;
            for (Segmento r : linhas) {
                Optional<BigDecimal> q = naColuna(r, 180f, 215f, VALOR);
                if (q.isEmpty() || (quantidade != null && quantidade.compareTo(q.get()) != 0)) {
                    pendencias.put(campo, "Quantidade de \"" + item + "\" não reconhecida; confira no documento.");
                    return null;
                }
                quantidade = q.get();
            }
            return quantidade;
        }

        /**
         * Preço unitário com tributos (coluna "Preço unit (R$) com tributos" dos itens da fatura) da linha
         * cujo item começa com {@code item}. No exemplo, o consumo vem numa linha só (TUSD e TE juntas);
         * quando vem em duas linhas, TUSD e TE, a tarifa é a soma dos dois preços.
         */
        BigDecimal precoDoItem(String campo, String item) {
            List<Segmento> linhas = linhasDoItem(campo, item);
            if (linhas == null || linhas.isEmpty()) {
                return null;
            }
            BigDecimal soma = BigDecimal.ZERO;
            for (Segmento r : linhas) {
                Optional<BigDecimal> p = naColuna(r, 215f, 250f, PRECO);
                if (p.isEmpty()) {
                    pendencias.put(campo, "Preço unitário de \"" + item + "\" não reconhecido; confira no documento.");
                    return null;
                }
                soma = soma.add(p.get());
            }
            return soma;
        }
    }
}

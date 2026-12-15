package br.com.emconta.importacao;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Demonstração local (6/8): associados, UCs, vínculos com usina, oportunidades do funil e cobranças históricas, tudo
 * SINTÉTICO, pelo próprio importador do GDASH (planilhas geradas em memória, num diretório temporário). Os ids
 * começam com {@code DEMO-}; o importador é idempotente por eles, então rodar de novo não duplica. Os vencimentos
 * acompanham a data de hoje, para o quadro de inadimplência ter cartões em várias colunas.
 *
 * <p>Situações: 11 ativos, 3 aguardando ativação, 2 inativos, 2 beneméritos e 2 em locação (20 associados), mais 2
 * oportunidades pendentes de assinatura e 1 perdida. Só com o profile {@code local} e
 * {@code emconta.demo.habilitado=true}.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "emconta.demo.habilitado", havingValue = "true")
@Order(60)
class DemoImportacaoLocal implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoImportacaoLocal.class);
    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final List<String> COLUNAS_CLIENTES = List.of(
            "GDASH_ID",
            "Responsável",
            "RM Responsável",
            "Nome/Razão Social",
            "CNPJ/CPF",
            "Número do Cliente",
            "Usina",
            "Email",
            "Telefone",
            "STATUS DO CLIENTE",
            "Data de Ativação",
            "Data de Captação",
            "Data de assinatura",
            "Nº da Instalação",
            "Ligação",
            "Consumo  médio (kWh)",
            "Desconto Percentual (%)",
            "Rua",
            "Nº da residência",
            "Bairro",
            "CEP",
            "Investidor",
            "Cidade",
            "Origem do Contato",
            "Valor Fatura Locação",
            "Motivo do Cancelamento/Perda",
            "FINANCEIRO",
            "DATA DE NEGATIVAÇÃO");

    private static final List<String> COLUNAS_COBRANCAS = List.of(
            "Empresa",
            "Id da cobrança",
            "Id do cliente",
            "Mes de referência",
            "Nome do cliente",
            "Número do cliente",
            "Nome da usina",
            "Status",
            "Data de vencimento",
            "Data de pagamento",
            "Valor total (R$)",
            "Valor pago (R$)",
            "Desconto (R$)",
            "Consumo Compensado (kWh)");

    private static final String[] NOMES = {
        "Ana Demo Prado", "Bruno Demo Lima", "Carla Demo Souza", "Diego Demo Ramos", "Elisa Demo Castro",
        "Fábio Demo Nunes", "Gabriela Demo Rocha", "Heitor Demo Alves", "Íris Demo Moura", "João Demo Teixeira",
        "Karina Demo Freitas", "Lucas Demo Barros", "Marina Demo Dias", "Nelson Demo Cardoso", "Olívia Demo Pires",
        "Paulo Demo Reis", "Quitéria Demo Melo", "Rafael Demo Gomes", "Sabrina Demo Lopes", "Tiago Demo Vieira",
        "Úrsula Demo Campos", "Vítor Demo Fonseca", "Wanda Demo Siqueira"
    };

    private static final String[] USINAS_ASSOCIACAO = {
        "Usina Demo Sol Nascente", "Usina Demo Serra Azul", "Usina Demo Rio Verde"
    };

    private static final Map<String, String> INVESTIDOR = Map.of(
            "Usina Demo Sol Nascente", "Investidor Demo Aurora",
            "Usina Demo Serra Azul", "Investidor Demo Cerrado",
            "Usina Demo Rio Verde", "Investidor Demo Pantanal",
            "Usina Demo Locação Norte", "Investidor Demo Aurora",
            "Usina Demo Locação Sul", "Investidor Demo Cerrado");

    /** Dias desde o vencimento da cobrança vencida, por cliente (sem entrada: nenhuma vencida). */
    private static final Map<Integer, Integer> DIAS_VENCIDA = Map.ofEntries(
            Map.entry(0, 5),
            Map.entry(1, 20),
            Map.entry(2, 42),
            Map.entry(3, 50),
            Map.entry(4, 58),
            Map.entry(5, 75),
            Map.entry(6, 160),
            Map.entry(7, 200),
            Map.entry(8, 30),
            Map.entry(9, 48),
            Map.entry(14, 400),
            Map.entry(18, 65));

    private final ImportadorGdash importador;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final String dominio;

    DemoImportacaoLocal(
            ImportadorGdash importador,
            JdbcClient jdbc,
            Clock clock,
            @Value("${emconta.demo.dominio}") String dominio) {
        this.importador = importador;
        this.jdbc = jdbc;
        this.clock = clock;
        this.dominio = dominio;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        long autor = jdbc.sql("select id from usuario where email = :e")
                .param("e", "admin@" + dominio)
                .query(Long.class)
                .single();
        LocalDate hoje = LocalDate.now(clock.withZone(FUSO));
        List<Map<String, String>> clientes = new ArrayList<>();
        List<Map<String, String>> cobrancas = new ArrayList<>();
        for (int i = 0; i < NOMES.length; i++) {
            Map<String, String> c = cliente(i);
            clientes.add(c);
            cobrancas.addAll(cobrancas(i, c, hoje));
        }
        Path pasta = Files.createTempDirectory("emconta-demo-");
        Path arquivoClientes =
                planilha(pasta.resolve("clientes-demo.xlsx"), ImportadorGdash.CLIENTES, COLUNAS_CLIENTES, clientes);
        Path arquivoCobrancas =
                planilha(pasta.resolve("cobrancas-demo.xlsx"), ImportadorGdash.COBRANCAS, COLUNAS_COBRANCAS, cobrancas);
        ImportadorGdash.Execucao e =
                importador.executar(new ImportadorGdash.Opcoes(arquivoClientes, arquivoCobrancas, pasta, autor, true));
        log.info("Demonstração local: importação sintética concluída {}", e.contagens());
    }

    private Map<String, String> cliente(int i) {
        String status;
        String usina;
        if (i <= 10) {
            status = "ATIVO";
            usina = USINAS_ASSOCIACAO[i % 3];
        } else if (i <= 13) {
            status = "CADASTRAR NO RATEIO";
            usina = USINAS_ASSOCIACAO[i % 3];
        } else if (i <= 15) {
            status = "UC INATIVA";
            usina = USINAS_ASSOCIACAO[i % 3];
        } else if (i <= 17) {
            status = "BENEMÉRITO";
            usina = USINAS_ASSOCIACAO[i % 3];
        } else if (i == 18) {
            status = "LOCAÇÃO";
            usina = "Usina Demo Locação Norte";
        } else if (i == 19) {
            status = "LOCAÇÃO";
            usina = "Usina Demo Locação Sul";
        } else if (i <= 21) {
            status = "PENDENTE ASSINATURA";
            usina = USINAS_ASSOCIACAO[i % 3];
        } else {
            status = "PERDIDO";
            usina = USINAS_ASSOCIACAO[i % 3];
        }
        Map<String, String> l = new LinkedHashMap<>();
        l.put("GDASH_ID", id(i));
        l.put("Responsável", "Vendedora Demo - vendedora@" + dominio);
        l.put("RM Responsável", "Vendedora Demo");
        l.put("Nome/Razão Social", NOMES[i]);
        l.put("CNPJ/CPF", cpf(i));
        l.put("Número do Cliente", uc(i));
        l.put("Usina", usina);
        l.put("Email", "cliente" + String.format("%02d", i + 1) + "@" + dominio);
        l.put("Telefone", "(67) 90000-" + String.format("%04d", 1000 + i));
        l.put("STATUS DO CLIENTE", status);
        l.put("Data de Ativação", "10/01/2026");
        l.put("Data de Captação", "02/12/2025");
        l.put("Data de assinatura", "05/01/2026");
        l.put("Nº da Instalação", String.valueOf(5_000_000 + i));
        l.put("Ligação", i % 2 == 0 ? "Monofásico" : "Trifásico");
        l.put("Consumo  médio (kWh)", String.valueOf(250 + i * 15));
        l.put("Desconto Percentual (%)", "20");
        l.put("Rua", "Rua Demonstração");
        l.put("Nº da residência", String.valueOf(100 + i));
        l.put("Bairro", "Centro");
        l.put("CEP", "79000000");
        l.put("Investidor", INVESTIDOR.get(usina));
        l.put("Cidade", "Campo Grande, MS, Brasil");
        l.put("Origem do Contato", "PROSPECÇÃO ATIVA");
        if (status.equals("LOCAÇÃO")) {
            l.put("Valor Fatura Locação", "320.5");
        }
        if (status.equals("PERDIDO")) {
            l.put("Motivo do Cancelamento/Perda", "Desistiu (demonstração)");
        }
        if (i == 8) {
            l.put("FINANCEIRO", "SCPC");
            l.put(
                    "DATA DE NEGATIVAÇÃO",
                    DATA.format(LocalDate.now(clock.withZone(FUSO)).minusDays(10)));
        } else if (i == 9) {
            l.put("FINANCEIRO", "PROTESTO");
            l.put(
                    "DATA DE NEGATIVAÇÃO",
                    DATA.format(LocalDate.now(clock.withZone(FUSO)).minusDays(5)));
        }
        return l;
    }

    /** Duas pagas nos meses anteriores, a vencida (quando houver) e uma aguardando pagamento a vencer. */
    private List<Map<String, String>> cobrancas(int i, Map<String, String> c, LocalDate hoje) {
        String status = c.get("STATUS DO CLIENTE");
        boolean cobra = status.equals("ATIVO") || status.equals("LOCAÇÃO") || status.equals("UC INATIVA");
        List<Map<String, String>> lista = new ArrayList<>();
        if (!cobra) {
            return lista;
        }
        BigDecimal valor = BigDecimal.valueOf(150 + i * 13.37).setScale(2, RoundingMode.HALF_UP);
        for (int m = 3; m >= 2; m--) {
            LocalDate venc = hoje.minusMonths(m).withDayOfMonth(10);
            lista.add(cobranca(i, c, "P" + m, venc, "Pago", venc.minusDays(2), valor));
        }
        Integer dias = DIAS_VENCIDA.get(i);
        if (dias != null) {
            lista.add(cobranca(i, c, "V", hoje.minusDays(dias), "Vencido", null, valor.add(BigDecimal.TEN)));
        }
        if (!status.equals("UC INATIVA")) {
            lista.add(cobranca(i, c, "A", hoje.plusDays(7), "Aguardando pagamento", null, valor));
        }
        return lista;
    }

    private Map<String, String> cobranca(
            int i,
            Map<String, String> c,
            String sufixo,
            LocalDate vencimento,
            String status,
            LocalDate pagamento,
            BigDecimal valor) {
        Map<String, String> l = new LinkedHashMap<>();
        l.put("Empresa", "Empresa Demo");
        l.put("Id da cobrança", id(i) + "-" + sufixo);
        l.put("Id do cliente", id(i));
        l.put("Mes de referência", YearMonth.from(vencimento.minusMonths(1)).toString());
        l.put("Nome do cliente", c.get("Nome/Razão Social"));
        l.put("Número do cliente", c.get("Número do Cliente"));
        l.put("Nome da usina", c.get("Usina"));
        l.put("Status", status);
        l.put("Data de vencimento", DATA.format(vencimento));
        l.put("Data de pagamento", pagamento == null ? "" : DATA.format(pagamento));
        l.put("Valor total (R$)", valor.toPlainString());
        l.put("Valor pago (R$)", pagamento == null ? "" : valor.toPlainString());
        l.put("Desconto (R$)", "20.00");
        l.put("Consumo Compensado (kWh)", "300");
        return l;
    }

    private static String id(int i) {
        return String.format("DEMO-C%02d", i + 1);
    }

    private static String uc(int i) {
        return String.format("7%09d", 100 + i);
    }

    /** CPF sintético válido e fixo por posição (o importador reconhece o mesmo cliente na próxima execução). */
    static String cpf(int i) {
        int[] d = new int[11];
        String base = String.format("%09d", 314_159_000 + i * 7919);
        for (int k = 0; k < 9; k++) {
            d[k] = base.charAt(k) - '0';
        }
        d[9] = digito(d, 9);
        d[10] = digito(d, 10);
        StringBuilder s = new StringBuilder();
        for (int v : d) {
            s.append(v);
        }
        return s.toString();
    }

    private static int digito(int[] d, int n) {
        int soma = 0;
        for (int k = 0; k < n; k++) {
            soma += d[k] * (n + 1 - k);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    private static Path planilha(Path arquivo, String aba, List<String> colunas, List<Map<String, String>> linhas)
            throws IOException {
        try (XSSFWorkbook livro = new XSSFWorkbook();
                OutputStream saida = Files.newOutputStream(arquivo)) {
            Sheet folha = livro.createSheet(aba);
            Row cabecalho = folha.createRow(0);
            for (int c = 0; c < colunas.size(); c++) {
                cabecalho.createCell(c).setCellValue(colunas.get(c));
            }
            for (int r = 0; r < linhas.size(); r++) {
                Row linha = folha.createRow(r + 1);
                for (int c = 0; c < colunas.size(); c++) {
                    String valor = linhas.get(r).get(colunas.get(c));
                    if (valor != null && !valor.isEmpty()) {
                        linha.createCell(c).setCellValue(valor);
                    }
                }
            }
            livro.write(saida);
        }
        return arquivo;
    }
}

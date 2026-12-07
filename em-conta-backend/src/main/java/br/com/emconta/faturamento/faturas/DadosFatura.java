package br.com.emconta.faturamento.faturas;

import br.com.emconta.faturamento.faturas.Faturas.Divergencia;
import br.com.emconta.faturamento.faturas.Faturas.Origem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Campos da fatura da concessionária respaldados pelo protótipo (conta da concessionária e dados
 * energéticos). Essenciais: competência e valor da conta (a UC é a da importação). Os demais podem não
 * constar e ficam nulos ("não identificado"), nunca zero. Nenhum campo de cobrança Em Conta aparece aqui.
 *
 * <p>Os limites conferidos são técnicos (formato, sinal e casas decimais das colunas); nenhuma regra de
 * negócio sobre os valores foi definida.
 */
public record DadosFatura(
        YearMonth competencia,
        BigDecimal valorConta,
        LocalDate vencimento,
        LocalDate leituraInicio,
        LocalDate leituraFim,
        BigDecimal consumoKwh,
        BigDecimal energiaCompensadaKwh,
        BigDecimal tarifaKwh) {

    /**
     * Sem a tarifa: as faturas e testes anteriores ao M12 continuam valendo. {@code tarifaKwh} é o preço
     * unitário com tributos do item de consumo (R$/kWh, até 6 casas), base da cobrança no modelo Associação.
     */
    public DadosFatura(
            YearMonth competencia,
            BigDecimal valorConta,
            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,
            BigDecimal consumoKwh,
            BigDecimal energiaCompensadaKwh) {
        this(competencia, valorConta, vencimento, leituraInicio, leituraFim, consumoKwh, energiaCompensadaKwh, null);
    }

    /** Campos na ordem de apresentação. */
    public static final List<String> CAMPOS = List.of(
            "competencia",
            "valorConta",
            "vencimento",
            "leituraInicio",
            "leituraFim",
            "consumoKwh",
            "energiaCompensadaKwh",
            "tarifaKwh");

    static final DadosFatura VAZIO = new DadosFatura(null, null, null, null, null, null, null, null);

    private static final BigDecimal MAXIMO_VALOR = new BigDecimal("9999999999.99");
    private static final BigDecimal MAXIMO_KWH = new BigDecimal("999999999.999");
    private static final BigDecimal MAXIMO_TARIFA = new BigDecimal("9999.999999");
    private static final int PRIMEIRO_ANO = 2000;
    private static final int ULTIMO_ANO = 2099;

    /** Idem, sem a tarifa. */
    public static DadosFatura informados(
            String competencia,
            BigDecimal valorConta,
            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,
            BigDecimal consumoKwh,
            BigDecimal energiaCompensadaKwh) {
        return informados(
                competencia, valorConta, vencimento, leituraInicio, leituraFim, consumoKwh, energiaCompensadaKwh, null);
    }

    /** Dados enviados na conferência, ainda como texto (competência) para a mensagem ser por campo. */
    public static DadosFatura informados(
            String competencia,
            BigDecimal valorConta,
            LocalDate vencimento,
            LocalDate leituraInicio,
            LocalDate leituraFim,
            BigDecimal consumoKwh,
            BigDecimal energiaCompensadaKwh,
            BigDecimal tarifaKwh) {
        Map<String, String> erros = new LinkedHashMap<>();
        YearMonth mes = null;
        if (competencia == null || competencia.isBlank()) {
            erros.put("competencia", "Informe a competência (mês de referência da fatura).");
        } else {
            try {
                mes = YearMonth.parse(competencia.strip());
                if (mes.getYear() < PRIMEIRO_ANO || mes.getYear() > ULTIMO_ANO) {
                    erros.put("competencia", "Competência fora do intervalo aceito.");
                }
            } catch (DateTimeParseException e) {
                erros.put("competencia", "Competência inválida. Use mês e ano (AAAA-MM).");
            }
        }
        if (valorConta == null) {
            erros.put("valorConta", "Informe o valor da conta da concessionária.");
        } else {
            conferirNumero(erros, "valorConta", valorConta, 2, MAXIMO_VALOR, "Valor inválido.");
        }
        conferirData(erros, "vencimento", vencimento);
        conferirData(erros, "leituraInicio", leituraInicio);
        conferirData(erros, "leituraFim", leituraFim);
        if (leituraInicio != null && leituraFim != null && leituraFim.isBefore(leituraInicio)) {
            erros.put("leituraFim", "O fim da leitura não pode ser anterior ao início.");
        }
        if (consumoKwh != null) {
            conferirNumero(erros, "consumoKwh", consumoKwh, 3, MAXIMO_KWH, "Consumo inválido.");
        }
        if (energiaCompensadaKwh != null) {
            conferirNumero(
                    erros, "energiaCompensadaKwh", energiaCompensadaKwh, 3, MAXIMO_KWH, "Energia compensada inválida.");
        }
        if (tarifaKwh != null) {
            conferirNumero(erros, "tarifaKwh", tarifaKwh, 6, MAXIMO_TARIFA, "Tarifa inválida.");
        }
        if (!erros.isEmpty()) {
            throw FalhaFaturas.camposInvalidos(erros);
        }
        return new DadosFatura(
                mes,
                valorConta.setScale(2),
                vencimento,
                leituraInicio,
                leituraFim,
                kwh(consumoKwh),
                kwh(energiaCompensadaKwh),
                kwh(tarifaKwh));
    }

    private static void conferirNumero(
            Map<String, String> erros, String campo, BigDecimal valor, int casas, BigDecimal maximo, String mensagem) {
        if (valor.signum() < 0) {
            erros.put(campo, mensagem + " Não use valor negativo.");
        } else if (valor.stripTrailingZeros().scale() > casas) {
            erros.put(campo, mensagem + " Use no máximo " + casas + " casas decimais.");
        } else if (valor.compareTo(maximo) > 0) {
            erros.put(campo, mensagem + " Acima do limite aceito.");
        }
    }

    private static void conferirData(Map<String, String> erros, String campo, LocalDate data) {
        if (data != null && (data.getYear() < PRIMEIRO_ANO || data.getYear() > ULTIMO_ANO)) {
            erros.put(campo, "Data fora do intervalo aceito.");
        }
    }

    private static BigDecimal kwh(BigDecimal valor) {
        if (valor == null) {
            return null;
        }
        BigDecimal semZeros = valor.stripTrailingZeros();
        return semZeros.scale() < 0 ? semZeros.setScale(0) : semZeros;
    }

    /** Forma canônica (campo → texto) para guardar em JSON e comparar; campos nulos ficam de fora. */
    Map<String, String> canonico() {
        Map<String, String> mapa = new LinkedHashMap<>();
        colocar(mapa, "competencia", competencia);
        colocar(
                mapa,
                "valorConta",
                valorConta == null ? null : valorConta.setScale(2).toPlainString());
        colocar(mapa, "vencimento", vencimento);
        colocar(mapa, "leituraInicio", leituraInicio);
        colocar(mapa, "leituraFim", leituraFim);
        colocar(mapa, "consumoKwh", consumoKwh == null ? null : kwh(consumoKwh).toPlainString());
        colocar(
                mapa,
                "energiaCompensadaKwh",
                energiaCompensadaKwh == null ? null : kwh(energiaCompensadaKwh).toPlainString());
        colocar(mapa, "tarifaKwh", tarifaKwh == null ? null : kwh(tarifaKwh).toPlainString());
        return mapa;
    }

    private static void colocar(Map<String, String> mapa, String campo, Object valor) {
        if (valor != null) {
            mapa.put(campo, valor.toString());
        }
    }

    static DadosFatura deCanonico(Map<String, String> mapa) {
        if (mapa == null) {
            return null;
        }
        return new DadosFatura(
                mapa.containsKey("competencia") ? YearMonth.parse(mapa.get("competencia")) : null,
                numero(mapa.get("valorConta")),
                data(mapa.get("vencimento")),
                data(mapa.get("leituraInicio")),
                data(mapa.get("leituraFim")),
                numero(mapa.get("consumoKwh")),
                numero(mapa.get("energiaCompensadaKwh")),
                numero(mapa.get("tarifaKwh")));
    }

    private static BigDecimal numero(String valor) {
        return valor == null ? null : new BigDecimal(valor);
    }

    private static LocalDate data(String valor) {
        return valor == null ? null : LocalDate.parse(valor);
    }

    /** Campos em que esta fatura difere da {@code existente} (valores canônicos; ausente = nulo). */
    List<Divergencia> divergenciasDe(DadosFatura existente) {
        Map<String, String> deste = canonico();
        Map<String, String> daExistente = existente.canonico();
        List<Divergencia> lista = new ArrayList<>();
        for (String campo : CAMPOS) {
            if (!Objects.equals(deste.get(campo), daExistente.get(campo))) {
                lista.add(new Divergencia(campo, daExistente.get(campo), deste.get(campo)));
            }
        }
        return lista;
    }

    /** Origem de cada campo conferido em relação ao extraído do documento. */
    Map<String, Origem> origemDiante(DadosFatura extraidos) {
        Map<String, String> conferido = canonico();
        Map<String, String> extraido = extraidos == null ? Map.of() : extraidos.canonico();
        Map<String, Origem> origem = new LinkedHashMap<>();
        for (String campo : CAMPOS) {
            String c = conferido.get(campo);
            String e = extraido.get(campo);
            Origem o;
            if (e == null) {
                o = c == null ? Origem.NAO_IDENTIFICADO : Origem.INFORMADO;
            } else {
                o = e.equals(c) ? Origem.EXTRAIDO : Origem.CORRIGIDO;
            }
            origem.put(campo, o);
        }
        return origem;
    }
}

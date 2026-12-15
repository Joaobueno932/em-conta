package br.com.emconta.configuracoes;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Configuração do simulador de economia: tarifas com e sem tributos, impostos, bandeiras, tabelas de COSIP, consumo
 * mínimo por ligação, usina de referência, reajuste da projeção e textos da proposta. É também a fonte da tarifa sem
 * tributos da cobrança (M12). O formato JSON é o mesmo do simulador original; os valores iniciais são os da planilha
 * "SIMULADOR DE ECONOMIA_Em Conta_ASSOCIAÇÃO". Os números são {@code double}, como no Excel e no simulador original,
 * para os cálculos baterem centavo a centavo.
 */
public record ConfiguracaoSimulador(
        String vigenciaTarifas,
        Impostos impostos,
        Tarifas tarifas,
        Bandeiras bandeiras,
        List<FaixaCosip> cosipResidencial,
        List<FaixaCosip> cosipDemais,
        ConsumoMinimo consumoMinimo,
        Usina usina,
        Projecao projecao,
        double descontoPadrao,
        int validadePropostaDias,
        Institucional institucional,
        List<String> observacoesProposta) {

    /** ICMS, PIS e COFINS (frações). {@code pisCofinsDemanda} só entra no gross-up da tarifa de demanda. */
    public record Impostos(double icms, double pis, double cofins, double pisCofinsDemanda) {}

    /** Tarifa em R$/kWh sem tributos, com a alíquota de PIS+COFINS da própria linha da planilha. */
    public record Tarifa(double semImposto, double pisCofins) {}

    /** Tarifa de demanda em R$/kW sem tributos; o PIS/COFINS vem de {@code impostos.pisCofinsDemanda}. */
    public record TarifaDemanda(double semImposto) {}

    public record Tarifas(
            Tarifa baixaTensao, Tarifa baixaTensaoB4, Tarifa foraPonta, Tarifa ponta, TarifaDemanda demanda) {}

    /** Adicional por bandeira, em R$/kWh. */
    public record Bandeiras(
            @JsonProperty("VERDE") double verde,
            @JsonProperty("AMARELA") double amarela,
            @JsonProperty("VERMELHA_P1") double vermelhaP1,
            @JsonProperty("VERMELHA_P2") double vermelhaP2) {}

    /** Faixa da COSIP: a busca usa a primeira faixa cujo máximo é maior ou igual ao consumo. */
    public record FaixaCosip(double minimo, double maximo, double valor) {}

    /** Consumo mínimo faturável por tipo de ligação, em kWh. */
    public record ConsumoMinimo(
            @JsonProperty("MONOFASICO") double monofasico,
            @JsonProperty("BIFASICO") double bifasico,
            @JsonProperty("TRIFASICO") double trifasico,
            @JsonProperty("MEDIA_TENSAO") double mediaTensao) {}

    public record Usina(double capacidadeReferenciaKwhMes, double potenciaReferenciaKwp) {}

    /** Reajuste anual composto (1,05 = 5% ao ano) e número de anos da projeção. */
    public record Projecao(double reajusteAnual, int anos) {}

    public record Institucional(
            String nomeEmpresa, String distribuidora, String whatsapp, String whatsappLink, String site) {}

    /**
     * Tarifa sem tributos que a cobrança usa para a classificação: B4 tem a sua; B1, B2, B3 e MT usam a de baixa
     * tensão (a mesma regra do simulador, que aplica a tarifa de baixa tensão à parcela compensável).
     */
    public Tarifa tarifaBaixaTensao(ClassificacaoTarifaria classificacao) {
        return classificacao == ClassificacaoTarifaria.B4 ? tarifas.baixaTensaoB4() : tarifas.baixaTensao();
    }

    /** Valores da planilha do simulador (vigência das tarifas em 08/04/2026). */
    public static ConfiguracaoSimulador padrao() {
        double pisCofins = 0.0165 + 0.076;
        return new ConfiguracaoSimulador(
                "2026-04-08",
                new Impostos(0.17, 0.0165, 0.076, 0.0608),
                new Tarifas(
                        new Tarifa(0.9866, pisCofins),
                        new Tarifa(0.7204, pisCofins),
                        new Tarifa(0.48504, 0),
                        new Tarifa(2.38151, 0),
                        new TarifaDemanda(35.79)),
                new Bandeiras(0, 0.01885, 0.04463, 0.07877),
                List.of(
                        new FaixaCosip(0, 100, 0),
                        new FaixaCosip(101, 150, 27.627396297284537),
                        new FaixaCosip(151, 200, 30.697106996982821),
                        new FaixaCosip(201, 250, 42.975949795775954),
                        new FaixaCosip(251, 300, 46.04566049547423),
                        new FaixaCosip(301, 400, 49.115371195172514),
                        new FaixaCosip(401, 500, 55.254792594569075),
                        new FaixaCosip(501, 600, 58.324503294267359),
                        new FaixaCosip(601, 700, 61.394213993965643),
                        new FaixaCosip(701, 800, 64.463924693663913),
                        new FaixaCosip(801, 900, 70.60334609306048),
                        new FaixaCosip(901, 1000, 76.742767492457048),
                        new FaixaCosip(1001, 1500, 82.882188891853616),
                        new FaixaCosip(1500, 99999, 92.09)),
                List.of(
                        new FaixaCosip(0, 100, 3.07),
                        new FaixaCosip(101, 150, 58.32),
                        new FaixaCosip(151, 200, 85.951899591551907),
                        new FaixaCosip(201, 400, 138.13698148642268),
                        new FaixaCosip(401, 600, 159.62495638431068),
                        new FaixaCosip(601, 800, 174.97350988280206),
                        new FaixaCosip(801, 1000, 190.32206338129348),
                        new FaixaCosip(1001, 1500, 208.74032757948319),
                        new FaixaCosip(1501, 5000, 300.83164857043164),
                        new FaixaCosip(5001, 99999, 362.22586256439723)),
                new ConsumoMinimo(30, 50, 100, 0),
                new Usina(24000, 198),
                new Projecao(1.05, 5),
                0.2,
                30,
                new Institucional(
                        "Em Conta Energia Renovável — Associação",
                        "Energisa MS",
                        "(67) 99731-4368",
                        "https://wa.me/5567997314368",
                        "sistema.fiems.com.br/agentes-energia"),
                List.of(
                        "Valores estimados com base na tarifa vigente e taxas da concessionária.",
                        "Esta simulação apresenta uma estimativa de economia com base no consumo médio da unidade.",
                        "Os valores podem variar conforme o consumo real de energia compensada."));
    }

    private static final Pattern DATA = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern URL = Pattern.compile("https?://\\S+");

    /**
     * Mesmas regras do simulador original: valores não negativos, frações menores que 100%, faixas de COSIP em ordem
     * crescente de máximo, desconto padrão inteiro em porcento. Devolve campo → mensagem; vazio quando válida.
     */
    public Map<String, String> validar() {
        Map<String, String> erros = new java.util.LinkedHashMap<>();
        if (vigenciaTarifas == null || !DATA.matcher(vigenciaTarifas).matches()) {
            erros.put("vigenciaTarifas", "Data de vigência inválida.");
        }
        if (impostos == null) {
            erros.put("impostos", "Informe os impostos.");
        } else {
            fracao(erros, "impostos.icms", impostos.icms(), "O ICMS");
            fracao(erros, "impostos.pis", impostos.pis(), "O PIS");
            fracao(erros, "impostos.cofins", impostos.cofins(), "O COFINS");
            fracao(erros, "impostos.pisCofinsDemanda", impostos.pisCofinsDemanda(), "O PIS/COFINS da demanda");
        }
        if (tarifas == null
                || tarifas.baixaTensao() == null
                || tarifas.baixaTensaoB4() == null
                || tarifas.foraPonta() == null
                || tarifas.ponta() == null
                || tarifas.demanda() == null) {
            erros.put("tarifas", "Informe todas as tarifas.");
        } else {
            tarifa(erros, "tarifas.baixaTensao", tarifas.baixaTensao());
            tarifa(erros, "tarifas.baixaTensaoB4", tarifas.baixaTensaoB4());
            tarifa(erros, "tarifas.foraPonta", tarifas.foraPonta());
            tarifa(erros, "tarifas.ponta", tarifas.ponta());
            naoNegativo(erros, "tarifas.demanda.semImposto", tarifas.demanda().semImposto(), "A tarifa de demanda");
        }
        if (bandeiras == null) {
            erros.put("bandeiras", "Informe as bandeiras.");
        } else {
            naoNegativo(erros, "bandeiras.VERDE", bandeiras.verde(), "A bandeira verde");
            naoNegativo(erros, "bandeiras.AMARELA", bandeiras.amarela(), "A bandeira amarela");
            naoNegativo(erros, "bandeiras.VERMELHA_P1", bandeiras.vermelhaP1(), "A bandeira vermelha P1");
            naoNegativo(erros, "bandeiras.VERMELHA_P2", bandeiras.vermelhaP2(), "A bandeira vermelha P2");
        }
        faixas(erros, "cosipResidencial", cosipResidencial);
        faixas(erros, "cosipDemais", cosipDemais);
        if (consumoMinimo == null) {
            erros.put("consumoMinimo", "Informe o consumo mínimo.");
        } else {
            naoNegativo(erros, "consumoMinimo.MONOFASICO", consumoMinimo.monofasico(), "O mínimo do monofásico");
            naoNegativo(erros, "consumoMinimo.BIFASICO", consumoMinimo.bifasico(), "O mínimo do bifásico");
            naoNegativo(erros, "consumoMinimo.TRIFASICO", consumoMinimo.trifasico(), "O mínimo do trifásico");
            naoNegativo(erros, "consumoMinimo.MEDIA_TENSAO", consumoMinimo.mediaTensao(), "O mínimo da média tensão");
        }
        if (usina == null) {
            erros.put("usina", "Informe a usina de referência.");
        } else {
            if (!(usina.capacidadeReferenciaKwhMes() > 0) || Double.isInfinite(usina.capacidadeReferenciaKwhMes())) {
                erros.put("usina.capacidadeReferenciaKwhMes", "A capacidade da usina deve ser maior que zero.");
            }
            if (!(usina.potenciaReferenciaKwp() > 0) || Double.isInfinite(usina.potenciaReferenciaKwp())) {
                erros.put("usina.potenciaReferenciaKwp", "A potência da usina deve ser maior que zero.");
            }
        }
        if (projecao == null) {
            erros.put("projecao", "Informe a projeção.");
        } else {
            if (!(projecao.reajusteAnual() >= 1)) {
                erros.put("projecao.reajusteAnual", "O reajuste anual deve ser 1 ou maior (1,05 = 5% ao ano).");
            } else if (projecao.reajusteAnual() > 2) {
                erros.put("projecao.reajusteAnual", "Reajuste anual acima de 100% ao ano não faz sentido.");
            }
            if (projecao.anos() < 1 || projecao.anos() > 30) {
                erros.put("projecao.anos", "A projeção deve ter de 1 a 30 anos.");
            }
        }
        fracao(erros, "descontoPadrao", descontoPadrao, "O desconto padrão");
        if (!erros.containsKey("descontoPadrao")
                && Math.abs(descontoPadrao * 100 - Math.round(descontoPadrao * 100)) >= 1e-9) {
            erros.put("descontoPadrao", "O desconto padrão deve ser um número inteiro de porcento (ex.: 20%).");
        }
        if (validadePropostaDias < 1 || validadePropostaDias > 365) {
            erros.put("validadePropostaDias", "A validade deve ser de 1 a 365 dias.");
        }
        if (institucional == null) {
            erros.put("institucional", "Informe os dados institucionais.");
        } else {
            texto(erros, "institucional.nomeEmpresa", institucional.nomeEmpresa(), "Informe o nome da empresa.");
            texto(erros, "institucional.distribuidora", institucional.distribuidora(), "Informe a distribuidora.");
            texto(erros, "institucional.whatsapp", institucional.whatsapp(), "Informe o WhatsApp.");
            if (institucional.whatsappLink() == null
                    || !URL.matcher(institucional.whatsappLink().strip()).matches()) {
                erros.put("institucional.whatsappLink", "Link do WhatsApp inválido.");
            }
            texto(erros, "institucional.site", institucional.site(), "Informe o site.");
        }
        if (observacoesProposta == null || observacoesProposta.isEmpty()) {
            erros.put("observacoesProposta", "Mantenha ao menos uma observação na proposta.");
        } else {
            for (int i = 0; i < observacoesProposta.size(); i++) {
                String o = observacoesProposta.get(i);
                if (o == null || o.isBlank()) {
                    erros.put("observacoesProposta[" + i + "]", "A observação não pode ficar vazia.");
                } else if (o.length() > 300) {
                    erros.put("observacoesProposta[" + i + "]", "Use até 300 caracteres.");
                }
            }
        }
        return erros;
    }

    /**
     * Pares caminho → valor de todos os campos, para a auditoria registrar só o que mudou entre duas versões
     * (ex.: {@code tarifas.baixaTensao.semImposto}, {@code cosipDemais[3].valor}).
     */
    public Map<String, String> campos() {
        Map<String, String> c = new java.util.LinkedHashMap<>();
        c.put("vigenciaTarifas", vigenciaTarifas);
        c.put("impostos.icms", n(impostos.icms()));
        c.put("impostos.pis", n(impostos.pis()));
        c.put("impostos.cofins", n(impostos.cofins()));
        c.put("impostos.pisCofinsDemanda", n(impostos.pisCofinsDemanda()));
        tarifaCampos(c, "tarifas.baixaTensao", tarifas.baixaTensao());
        tarifaCampos(c, "tarifas.baixaTensaoB4", tarifas.baixaTensaoB4());
        tarifaCampos(c, "tarifas.foraPonta", tarifas.foraPonta());
        tarifaCampos(c, "tarifas.ponta", tarifas.ponta());
        c.put("tarifas.demanda.semImposto", n(tarifas.demanda().semImposto()));
        c.put("bandeiras.VERDE", n(bandeiras.verde()));
        c.put("bandeiras.AMARELA", n(bandeiras.amarela()));
        c.put("bandeiras.VERMELHA_P1", n(bandeiras.vermelhaP1()));
        c.put("bandeiras.VERMELHA_P2", n(bandeiras.vermelhaP2()));
        faixaCampos(c, "cosipResidencial", cosipResidencial);
        faixaCampos(c, "cosipDemais", cosipDemais);
        c.put("consumoMinimo.MONOFASICO", n(consumoMinimo.monofasico()));
        c.put("consumoMinimo.BIFASICO", n(consumoMinimo.bifasico()));
        c.put("consumoMinimo.TRIFASICO", n(consumoMinimo.trifasico()));
        c.put("consumoMinimo.MEDIA_TENSAO", n(consumoMinimo.mediaTensao()));
        c.put("usina.capacidadeReferenciaKwhMes", n(usina.capacidadeReferenciaKwhMes()));
        c.put("usina.potenciaReferenciaKwp", n(usina.potenciaReferenciaKwp()));
        c.put("projecao.reajusteAnual", n(projecao.reajusteAnual()));
        c.put("projecao.anos", Integer.toString(projecao.anos()));
        c.put("descontoPadrao", n(descontoPadrao));
        c.put("validadePropostaDias", Integer.toString(validadePropostaDias));
        c.put("institucional.nomeEmpresa", institucional.nomeEmpresa());
        c.put("institucional.distribuidora", institucional.distribuidora());
        c.put("institucional.whatsapp", institucional.whatsapp());
        c.put("institucional.whatsappLink", institucional.whatsappLink());
        c.put("institucional.site", institucional.site());
        List<String> obs = observacoesProposta == null ? List.of() : new ArrayList<>(observacoesProposta);
        for (int i = 0; i < obs.size(); i++) {
            c.put("observacoesProposta[" + i + "]", obs.get(i));
        }
        return c;
    }

    private static void tarifaCampos(Map<String, String> c, String prefixo, Tarifa t) {
        c.put(prefixo + ".semImposto", n(t.semImposto()));
        c.put(prefixo + ".pisCofins", n(t.pisCofins()));
    }

    private static void faixaCampos(Map<String, String> c, String prefixo, List<FaixaCosip> faixas) {
        for (int i = 0; i < faixas.size(); i++) {
            FaixaCosip f = faixas.get(i);
            c.put(prefixo + "[" + i + "].minimo", n(f.minimo()));
            c.put(prefixo + "[" + i + "].maximo", n(f.maximo()));
            c.put(prefixo + "[" + i + "].valor", n(f.valor()));
        }
    }

    private static String n(double v) {
        return new java.math.BigDecimal(Double.toString(v)).stripTrailingZeros().toPlainString();
    }

    private static void naoNegativo(Map<String, String> erros, String campo, double v, String nome) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            erros.put(campo, nome + " deve ser um número.");
        } else if (v < 0) {
            erros.put(campo, nome + " não pode ser negativo.");
        }
    }

    private static void fracao(Map<String, String> erros, String campo, double v, String nome) {
        naoNegativo(erros, campo, v, nome);
        if (!erros.containsKey(campo) && v >= 1) {
            erros.put(campo, nome + " deve ser menor que 100%.");
        }
    }

    private static void tarifa(Map<String, String> erros, String prefixo, Tarifa t) {
        naoNegativo(erros, prefixo + ".semImposto", t.semImposto(), "A tarifa");
        fracao(erros, prefixo + ".pisCofins", t.pisCofins(), "O PIS/COFINS");
    }

    private static void texto(Map<String, String> erros, String campo, String v, String mensagem) {
        if (v == null || v.isBlank()) {
            erros.put(campo, mensagem);
        } else if (v.length() > 200) {
            erros.put(campo, "Use até 200 caracteres.");
        }
    }

    private static void faixas(Map<String, String> erros, String campo, List<FaixaCosip> faixas) {
        if (faixas == null || faixas.isEmpty()) {
            erros.put(campo, "Informe ao menos uma faixa de COSIP.");
            return;
        }
        if (faixas.size() > 50) {
            erros.put(campo, "Use até 50 faixas.");
            return;
        }
        for (int i = 0; i < faixas.size(); i++) {
            FaixaCosip f = faixas.get(i);
            if (f == null) {
                erros.put(campo + "[" + i + "]", "Faixa vazia.");
                continue;
            }
            naoNegativo(erros, campo + "[" + i + "].minimo", f.minimo(), "O mínimo da faixa");
            naoNegativo(erros, campo + "[" + i + "].maximo", f.maximo(), "O máximo da faixa");
            naoNegativo(erros, campo + "[" + i + "].valor", f.valor(), "O valor da COSIP");
            if (i > 0
                    && faixas.get(i - 1) != null
                    && f.maximo() <= faixas.get(i - 1).maximo()) {
                erros.put(campo + "[" + i + "].maximo", "As faixas devem estar em ordem crescente de consumo máximo.");
            }
        }
    }
}

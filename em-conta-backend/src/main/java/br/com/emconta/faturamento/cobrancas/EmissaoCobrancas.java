package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.associados.CatalogoAssociados;
import br.com.emconta.associados.CicloAssociados;
import br.com.emconta.associados.ModeloComercial;
import br.com.emconta.associados.PendenciasAssociados;
import br.com.emconta.associados.SituacaoAssociado;
import br.com.emconta.associados.UnidadesConsumidoras;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.configuracoes.ClassificacaoTarifaria;
import br.com.emconta.configuracoes.ConfiguracoesSimulador;
import br.com.emconta.configuracoes.ParametroSistema;
import br.com.emconta.configuracoes.ParametrosSistema;
import br.com.emconta.faturamento.FaturaSubstituida;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Aptidao;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Cobranca;
import br.com.emconta.faturamento.cobrancas.Cobrancas.OrigemTarifa;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Situacao;
import br.com.emconta.faturamento.cobrancas.Cobrancas.TipoEvento;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import br.com.emconta.integracoes.FalhaS360;
import br.com.emconta.integracoes.PagamentosS360;
import br.com.emconta.integracoes.PagamentosS360.Boleto;
import br.com.emconta.integracoes.PagamentosS360.Titulo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Emissão das cobranças na Solução 360 (M12, decisões provisórias de 07/12/2026).
 *
 * <ul>
 *   <li>A cobrança nasce de uma fatura vigente e conferida da UC e competência; uma ativa por associado, UC e
 *       competência.
 *   <li>Cálculo (DP-11) só no modelo Associação: kWh compensado × tarifa sem tributos × (1 − desconto). Os demais
 *       modelos ficam bloqueados ("regra de cálculo não definida para o modelo comercial"). A tarifa é a da
 *       configuração vigente do simulador, escolhida pela classificação tarifária da UC (B4 tem a sua; as demais
 *       usam a de baixa tensão); UC sem classificação não emite. A tarifa lida da fatura fica só como referência. A
 *       tarifa, a classificação e a versão da configuração usadas ficam gravadas.
 *   <li>DP-12: sem endereço completo do pagador, a emissão é bloqueada e abre pendência no associado.
 *   <li>O título leva o código da cobrança no {@code historico}. Sem resposta na criação, a cobrança fica
 *       PROCESSANDO com "emissão incerta"; antes de qualquer nova tentativa, o título é procurado pelo código e
 *       adotado se existir. Antes de pedir o boleto de novo, confere se o título já tem boleto.
 * </ul>
 */
@Service
public class EmissaoCobrancas {

    private static final Logger log = LoggerFactory.getLogger(EmissaoCobrancas.class);
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final JdbcClient jdbc;
    private final RegistroCobrancas registro;
    private final ConciliacaoCobrancas conciliacao;
    private final PagamentosS360 s360;
    private final UnidadesConsumidoras ucs;
    private final CatalogoAssociados associados;
    private final PendenciasAssociados pendencias;
    private final ParametrosSistema parametros;
    private final TransactionTemplate transacao;
    private final Clock clock;
    private final CicloAssociados ciclo;
    private final ConfiguracoesSimulador simulador;

    EmissaoCobrancas(
            JdbcClient jdbc,
            RegistroCobrancas registro,
            ConciliacaoCobrancas conciliacao,
            PagamentosS360 s360,
            UnidadesConsumidoras ucs,
            CatalogoAssociados associados,
            PendenciasAssociados pendencias,
            ParametrosSistema parametros,
            TransactionTemplate transacao,
            Clock clock,
            CicloAssociados ciclo,
            ConfiguracoesSimulador simulador) {
        this.ciclo = ciclo;
        this.simulador = simulador;
        this.jdbc = jdbc;
        this.registro = registro;
        this.conciliacao = conciliacao;
        this.s360 = s360;
        this.ucs = ucs;
        this.associados = associados;
        this.pendencias = pendencias;
        this.parametros = parametros;
        this.transacao = transacao;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ conferência (GC e lote)

    /**
     * Base de cálculo e aptidão de uma UC na competência. A tarifa é a sem tributos da configuração vigente do
     * simulador para a classificação da UC; {@code tarifaFaturaKwh} é a lida da fatura, só como referência.
     * {@code vencimentoInformado} substitui o sugerido.
     */
    public record Conferencia(
            long ucId,
            long associadoId,
            String associadoNome,
            String ucNumero,
            YearMonth competencia,
            Aptidao aptidao,
            List<String> motivos,
            Long faturaId,
            BigDecimal energiaKwh,
            BigDecimal tarifaKwh,
            OrigemTarifa tarifaOrigem,
            ClassificacaoTarifaria classificacaoTarifaria,
            Integer configuracaoSimuladorVersao,
            BigDecimal tarifaFaturaKwh,
            BigDecimal descontoPercentual,
            BigDecimal valor,
            LocalDate vencimento,
            String modeloComercial,
            Long cobrancaExistenteId) {}

    private record Fatura(long id, String conferencia, BigDecimal energia, BigDecimal tarifa) {}

    public Conferencia conferir(long ucId, YearMonth competencia, LocalDate vencimentoInformado) {
        ResumoUc uc = ucs.obter(ucId)
                .orElseThrow(
                        () -> FalhaFaturas.naoEncontrado("UC_NAO_ENCONTRADA", "Unidade consumidora não encontrada."));
        List<String> impeditivos = new ArrayList<>();
        List<String> alertas = new ArrayList<>();
        Optional<Cobranca> existente = registro.ativa(ucId, competencia);
        Fatura fatura = jdbc.sql("select id, conferencia, energia_compensada_kwh, tarifa_kwh from fatura_concessionaria"
                        + " where uc_id = :uc and competencia = :c and vigente")
                .param("uc", ucId)
                .param("c", competencia.toString())
                .query((rs, n) -> new Fatura(rs.getLong(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4)))
                .optional()
                .orElse(null);
        if (fatura == null) {
            impeditivos.add("Fatura da concessionária não registrada para a competência");
        } else if (!"CONFERIDA".equals(fatura.conferencia())) {
            impeditivos.add("Fatura da concessionária com conferência pendente");
        }
        BigDecimal energia = fatura == null ? null : fatura.energia();
        if (fatura != null && (energia == null || energia.signum() <= 0)) {
            impeditivos.add("Energia compensada não informada na fatura");
        }
        Optional<ModeloComercial> modelo = associados.modeloComercial(uc.associadoId());
        if (modelo.isEmpty()) {
            impeditivos.add("Modelo comercial não informado no associado");
        } else if (modelo.get() != ModeloComercial.ASSOCIACAO) {
            impeditivos.add("Regra de cálculo não definida para o modelo comercial "
                    + modelo.get().rotulo());
        }
        // Fonte única: a tarifa sem tributos da configuração do simulador vigente na competência, pela classificação
        // da UC. A versão usada fica gravada na cobrança.
        ClassificacaoTarifaria classificacao = uc.classificacaoTarifaria();
        BigDecimal tarifa = null;
        OrigemTarifa origem = null;
        Integer versaoConfiguracao = null;
        Optional<ConfiguracoesSimulador.Versao> naCompetencia = simulador.vigenteNaCompetencia(competencia);
        if (classificacao == null) {
            impeditivos.add("UC sem classificação tarifária (informe B1, B2, B3, B4 ou MT na UC)");
        } else if (naCompetencia.isEmpty()) {
            impeditivos.add("Nenhuma configuração do simulador vigente na competência " + competencia
                    + " (cadastre uma versão com início até o fim do mês)");
        } else {
            ConfiguracoesSimulador.Versao vigente = naCompetencia.get();
            double semTributos =
                    vigente.configuracao().tarifaBaixaTensao(classificacao).semImposto();
            tarifa = BigDecimal.valueOf(semTributos);
            if (tarifa.signum() <= 0 || tarifa.stripTrailingZeros().scale() > 6) {
                impeditivos.add("Tarifa sem tributos da configuração do simulador inválida para a classificação "
                        + classificacao.name() + " (use um valor positivo com até 6 casas decimais)");
                tarifa = null;
            } else {
                origem = OrigemTarifa.SIMULADOR;
                versaoConfiguracao = vigente.numero();
            }
        }
        if (ciclo.situacao(uc.associadoId()).orElse(null) == SituacaoAssociado.BENEMERITO) {
            impeditivos.add("Associado benemérito não recebe cobrança");
        }
        if (cobradaNoGdash(ucId, competencia)) {
            impeditivos.add("Já cobrada no GDASH: há cobrança histórica do GDASH para a UC e competência");
        }
        // Desconto do associado; sem ele, o parâmetro geral; sem os dois, a emissão fica impedida.
        BigDecimal desconto = ciclo.descontoPercentual(uc.associadoId())
                .or(() -> parametros
                        .valor(ParametroSistema.COBRANCA_DESCONTO_PERCENTUAL)
                        .map(BigDecimal::valueOf))
                .orElse(null);
        if (desconto == null) {
            impeditivos.add("Desconto não informado no associado e desconto padrão da cobrança não configurado");
        }
        LocalDate vencimento = vencimentoInformado != null
                ? vencimentoInformado
                : parametros
                        .valor(ParametroSistema.COBRANCA_DIA_VENCIMENTO)
                        .map(dia -> competencia.plusMonths(1).atDay(dia))
                        .orElse(null);
        if (vencimento == null) {
            impeditivos.add("Informe o vencimento (dia de vencimento não configurado)");
        } else if (vencimento.isBefore(LocalDate.now(clock))) {
            impeditivos.add("Vencimento no passado");
        }
        CatalogoAssociados.Pagador pagador =
                associados.pagador(uc.associadoId()).orElse(null);
        if (pagador == null || !pagador.enderecoCompleto()) {
            impeditivos.add("Endereço do pagador incompleto (CEP, logradouro, número, bairro, cidade e UF)");
        }
        BigDecimal valor = null;
        if (energia != null && tarifa != null && desconto != null) {
            valor = energia.multiply(tarifa).multiply(CEM.subtract(desconto)).divide(CEM, 2, RoundingMode.HALF_UP);
            if (valor.signum() <= 0 && impeditivos.isEmpty()) {
                impeditivos.add("Valor calculado igual a zero");
            }
        }
        Aptidao aptidao;
        List<String> motivos;
        if (existente.isPresent()) {
            aptidao = Aptidao.EMITIDA;
            motivos = List.of("Já existe a cobrança " + existente.get().codigo() + " para a UC e competência");
        } else if (!impeditivos.isEmpty()) {
            aptidao = Aptidao.IMPEDITIVA;
            motivos = impeditivos;
        } else {
            aptidao = alertas.isEmpty() ? Aptidao.APTA : Aptidao.ALERTA;
            motivos = alertas;
        }
        return new Conferencia(
                ucId,
                uc.associadoId(),
                uc.associadoNome(),
                uc.numero(),
                competencia,
                aptidao,
                List.copyOf(motivos),
                fatura == null ? null : fatura.id(),
                energia,
                tarifa,
                origem,
                classificacao,
                versaoConfiguracao,
                fatura == null ? null : fatura.tarifa(),
                desconto,
                valor,
                vencimento,
                modelo.map(Enum::name).orElse(null),
                existente.map(Cobranca::id).orElse(null));
    }

    /** Cobrança histórica do GDASH na mesma UC e competência: a emissão é impedida para não cobrar duas vezes. */
    private boolean cobradaNoGdash(long ucId, YearMonth competencia) {
        return jdbc.sql("select count(*) from cobranca_gdash where uc_id = :uc and competencia = :c")
                        .param("uc", ucId)
                        .param("c", competencia.toString())
                        .query(Long.class)
                        .single()
                > 0;
    }

    // ------------------------------------------------------------------ emissão

    /** Gera a cobrança (se apta) e a envia à Solução 360. Devolve o id. */
    public long emitir(long ator, long ucId, YearMonth competencia, LocalDate vencimento) {
        long id;
        try {
            id = transacao.execute(status -> gerar(ator, ucId, competencia, vencimento));
        } catch (FalhaFaturas f) {
            // A pendência DP-12 fica mesmo com a emissão recusada (transação própria, depois do rollback).
            if ("COBRANCA_IMPEDIDA".equals(f.codigo())
                    && f.extras().get("motivos") instanceof List<?> motivos
                    && motivos.stream().anyMatch(m -> m.toString().startsWith("Endereço do pagador"))) {
                ucs.obter(ucId)
                        .ifPresent(uc -> pendencias.dadosPagadorIncompletos(
                                uc.associadoId(), "Endereço do pagador incompleto para emitir a cobrança (DP-12)"));
            }
            throw f;
        }
        enviar(id, ator);
        return id;
    }

    private long gerar(long ator, long ucId, YearMonth competencia, LocalDate vencimento) {
        ucs.travar(ucId);
        Conferencia c = conferir(ucId, competencia, vencimento);
        if (c.aptidao() == Aptidao.EMITIDA) {
            throw FalhaFaturas.conflito(
                    "COBRANCA_JA_EMITIDA", c.motivos().getFirst() + ".", Map.of("cobrancaId", c.cobrancaExistenteId()));
        }
        if (c.aptidao() == Aptidao.IMPEDITIVA) {
            throw FalhaFaturas.de(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "COBRANCA_IMPEDIDA",
                    String.join("; ", c.motivos()) + ".",
                    Map.of("motivos", c.motivos()));
        }
        Instant agora = clock.instant();
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        try {
            jdbc.sql("insert into cobranca (associado_id, uc_id, fatura_id, competencia, situacao, modelo_comercial,"
                            + " energia_kwh, tarifa_kwh, tarifa_origem, classificacao_tarifaria,"
                            + " configuracao_simulador_versao, tarifa_fatura_kwh, desconto_percentual, valor, vencimento,"
                            + " criada_em, criada_por, atualizada_em) values (:a, :uc, :f, :c, 'PROCESSANDO', :m, :e, :t,"
                            + " :to, :cl, :cv, :tf, :d, :v, :venc, :agora, :ator, :agora)")
                    .param("a", c.associadoId())
                    .param("uc", ucId)
                    .param("f", c.faturaId())
                    .param("c", competencia.toString())
                    .param("m", c.modeloComercial())
                    .param("e", c.energiaKwh())
                    .param("t", c.tarifaKwh())
                    .param("to", c.tarifaOrigem().name())
                    .param("cl", c.classificacaoTarifaria().name())
                    .param("cv", c.configuracaoSimuladorVersao())
                    .param("tf", c.tarifaFaturaKwh())
                    .param("d", c.descontoPercentual())
                    .param("v", c.valor())
                    .param("venc", c.vencimento())
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .update(chave);
        } catch (DuplicateKeyException e) {
            throw FalhaFaturas.conflito("COBRANCA_JA_EMITIDA", "Já existe cobrança para a UC e competência.", null);
        }
        long id = chave.getKey().longValue();
        jdbc.sql("update cobranca set codigo = :codigo where id = :id")
                .param("codigo", Cobrancas.codigo(id, competencia))
                .param("id", id)
                .update();
        registro.evento(
                id,
                TipoEvento.GERADA,
                "Base: " + c.energiaKwh().stripTrailingZeros().toPlainString() + " kWh × R$ "
                        + c.tarifaKwh().stripTrailingZeros().toPlainString() + " (tarifa sem tributos "
                        + c.classificacaoTarifaria().name() + ", configuração do simulador v"
                        + c.configuracaoSimuladorVersao() + ") × (1 − "
                        + c.descontoPercentual().stripTrailingZeros().toPlainString() + "%)",
                ator,
                agora);
        // Recebeu a primeira cobrança da Em Conta: o associado aguardando ativação fica ativo.
        ciclo.primeiraCobrancaEmitida(ator, c.associadoId());
        return id;
    }

    /**
     * Leva a cobrança PROCESSANDO adiante na Solução 360: pagador, título (recuperando o de uma emissão incerta),
     * boleto e a primeira consulta. Falhas ficam no histórico; só a recusa vira FALHA.
     */
    public void enviar(long id, Long ator) {
        Cobranca c = registro.exigir(id);
        if (c.situacao() != Situacao.PROCESSANDO) {
            return;
        }
        Instant agora = clock.instant();
        String etapa = "pagador";
        try {
            String pessoa = garantirPagador(c, agora);
            String titulo = c.tituloIdExterno();
            if (titulo == null && c.emissaoIncerta()) {
                etapa = "recuperação do título";
                titulo = recuperarTitulo(c, pessoa, agora);
            }
            if (titulo == null) {
                etapa = "título";
                titulo = criarTitulo(c, pessoa, agora);
                if (titulo == null) {
                    return; // emissão incerta: nada mais até conferir
                }
            }
            String boleto = c.boletoIdExterno();
            if (boleto == null) {
                etapa = "boleto";
                boleto = garantirBoleto(c, titulo, agora);
            }
            if (boleto != null) {
                conciliacao.conciliar(id);
            }
        } catch (FalhaS360 f) {
            tratarFalha(c, etapa, f, ator);
        }
    }

    private String garantirPagador(Cobranca c, Instant agora) {
        Optional<String> vinculada = registro.pessoaS360(c.associadoId());
        if (vinculada.isPresent()) {
            return vinculada.get();
        }
        CatalogoAssociados.Pagador p = associados.pagador(c.associadoId()).orElseThrow();
        PagamentosS360.Pagador pagador = new PagamentosS360.Pagador(
                p.pessoaJuridica(),
                p.documento(),
                p.nome(),
                p.email(),
                p.telefone(),
                p.cep(),
                p.logradouro(),
                p.numero(),
                p.complemento(),
                p.bairro(),
                p.cidade(),
                p.uf());
        // Procura antes de criar: PJ por CNPJ, PF por CPF.
        Optional<String> existente = s360.localizarPessoa(pagador);
        String pessoa = existente.orElseGet(() -> s360.criarPessoa(pagador));
        registro.vincularPessoa(c.associadoId(), pessoa, agora);
        registro.evento(
                c.id(),
                TipoEvento.PAGADOR_VINCULADO,
                existente.isPresent() ? "Pessoa já cadastrada na Solução 360" : "Pessoa cadastrada na Solução 360",
                null,
                agora);
        return pessoa;
    }

    /** Título criado numa tentativa sem resposta: reconhecido pelo código da cobrança no histórico. */
    private String recuperarTitulo(Cobranca c, String pessoa, Instant agora) {
        Optional<Titulo> achado = s360.titulosDaPessoa(pessoa).stream()
                .filter(t -> t.historico() != null && t.historico().contains(c.codigo()))
                .findFirst();
        if (achado.isEmpty()) {
            return null;
        }
        jdbc.sql("update cobranca set titulo_id_externo = :t, emissao_incerta = false, pessoa_id_externo = :p,"
                        + " atualizada_em = :agora, versao = versao + 1 where id = :id")
                .param("t", achado.get().id())
                .param("p", pessoa)
                .param("agora", Timestamp.from(agora))
                .param("id", c.id())
                .update();
        registro.evento(
                c.id(),
                TipoEvento.TITULO_RECUPERADO,
                "Título " + achado.get().id() + " localizado pelo código no histórico; nenhum título novo foi criado",
                null,
                agora);
        return achado.get().id();
    }

    private String criarTitulo(Cobranca c, String pessoa, Instant agora) {
        String historico = c.codigo() + " · Em Conta · competência " + c.competencia();
        try {
            String id = s360.criarTitulo(new PagamentosS360.NovoTitulo(pessoa, c.vencimento(), historico, c.valor()));
            jdbc.sql("update cobranca set titulo_id_externo = :t, pessoa_id_externo = :p, emissao_incerta = false,"
                            + " falha_motivo = null, atualizada_em = :agora, versao = versao + 1 where id = :id")
                    .param("t", id)
                    .param("p", pessoa)
                    .param("agora", Timestamp.from(agora))
                    .param("id", c.id())
                    .update();
            registro.evento(c.id(), TipoEvento.TITULO_CRIADO, "Título " + id + " criado na Solução 360", null, agora);
            return id;
        } catch (FalhaS360 f) {
            if (f.tipo() == FalhaS360.Tipo.INCERTA) {
                jdbc.sql("update cobranca set emissao_incerta = true, pessoa_id_externo = :p, atualizada_em = :agora,"
                                + " versao = versao + 1 where id = :id")
                        .param("p", pessoa)
                        .param("agora", Timestamp.from(agora))
                        .param("id", c.id())
                        .update();
                registro.evento(
                        c.id(),
                        TipoEvento.EMISSAO_INCERTA,
                        "Sem resposta na criação do título; antes de nova tentativa o título será procurado pelo"
                                + " código " + c.codigo(),
                        null,
                        agora);
                return null;
            }
            throw f;
        }
    }

    /** Boleto do título: adota o que já existe; só pede quando o título não tem boleto e nada foi pedido. */
    private String garantirBoleto(Cobranca c, String titulo, Instant agora) {
        Optional<Titulo> t = s360.titulo(titulo);
        if (t.isPresent() && t.get().boletoId() != null) {
            jdbc.sql("update cobranca set boleto_id_externo = :b, atualizada_em = :agora, versao = versao + 1"
                            + " where id = :id")
                    .param("b", t.get().boletoId())
                    .param("agora", Timestamp.from(agora))
                    .param("id", c.id())
                    .update();
            return t.get().boletoId();
        }
        boolean solicitado =
                jdbc.sql("select count(*) from cobranca where id = :id and boleto_solicitado_em is not null")
                                .param("id", c.id())
                                .query(Long.class)
                                .single()
                        > 0;
        if (!solicitado) {
            jdbc.sql("update cobranca set boleto_solicitado_em = :agora where id = :id")
                    .param("agora", Timestamp.from(agora))
                    .param("id", c.id())
                    .update();
            s360.solicitarBoleto(titulo);
            registro.evento(
                    c.id(),
                    TipoEvento.BOLETO_SOLICITADO,
                    "Boleto e Pix solicitados (registro assíncrono)",
                    null,
                    agora);
            // O boleto aparece no título; a consulta periódica o adota.
            Optional<Titulo> depois = s360.titulo(titulo);
            if (depois.isPresent() && depois.get().boletoId() != null) {
                jdbc.sql("update cobranca set boleto_id_externo = :b, versao = versao + 1 where id = :id")
                        .param("b", depois.get().boletoId())
                        .param("id", c.id())
                        .update();
                return depois.get().boletoId();
            }
        }
        return null;
    }

    private void tratarFalha(Cobranca c, String etapa, FalhaS360 f, Long ator) {
        Instant agora = clock.instant();
        log.warn("Cobrança {}: falha na etapa {} da Solução 360 ({})", c.id(), etapa, f.tipo());
        switch (f.tipo()) {
            case RECUSADA, NAO_CONFIGURADO -> {
                jdbc.sql("update cobranca set situacao = 'FALHA', falha_motivo = :m, atualizada_em = :agora,"
                                + " versao = versao + 1 where id = :id")
                        .param("m", f.resumo())
                        .param("agora", Timestamp.from(agora))
                        .param("id", c.id())
                        .update();
                registro.evento(c.id(), TipoEvento.FALHA_EMISSAO, "Etapa " + etapa + ": " + f.resumo(), null, agora);
            }
            case INCERTA ->
                registro.evento(
                        c.id(),
                        TipoEvento.EMISSAO_INCERTA,
                        "Sem resposta na etapa " + etapa + "; será conferido antes de repetir",
                        null,
                        agora);
            case INDISPONIVEL ->
                registro.evento(
                        c.id(),
                        TipoEvento.S360_INDISPONIVEL,
                        "Solução 360 indisponível na etapa " + etapa + "; nova consulta automática",
                        null,
                        agora);
        }
    }

    // ------------------------------------------------------------------ lote

    /** Resultado por UC: cobrança gerada (com a situação após o envio) ou o motivo de não gerar. */
    public record ResultadoLote(long ucId, Long cobrancaId, String codigo, Situacao situacao, String erro) {}

    /** Limite técnico do lote (RN-FAT-15 não dá número; decisão provisória). */
    public static final int MAXIMO_LOTE = 200;

    public List<ResultadoLote> gerarLote(long ator, YearMonth competencia, List<Long> ucIds, LocalDate vencimento) {
        if (ucIds == null || ucIds.isEmpty() || ucIds.size() > MAXIMO_LOTE) {
            throw FalhaFaturas.camposInvalidos(Map.of("itens", "Selecione de 1 a " + MAXIMO_LOTE + " UCs."));
        }
        List<ResultadoLote> resultado = new ArrayList<>();
        for (long ucId : ucIds) {
            try {
                long id = emitir(ator, ucId, competencia, vencimento);
                Cobranca c = registro.exigir(id);
                resultado.add(new ResultadoLote(ucId, id, c.codigo(), c.situacao(), c.falhaMotivo()));
            } catch (FalhaFaturas f) {
                resultado.add(new ResultadoLote(ucId, null, null, null, f.getMessage()));
            }
        }
        return resultado;
    }

    /** Nova tentativa da cobrança com falha (ou parada em processamento): reaproveita a mesma cobrança. */
    public void novaTentativa(long ator, long id) {
        Cobranca c = registro.exigir(id);
        if (c.situacao() != Situacao.FALHA && c.situacao() != Situacao.PROCESSANDO) {
            throw FalhaFaturas.conflito(
                    "COBRANCA_SEM_FALHA", "Só cobrança com falha ou em processamento pode ter nova tentativa.", null);
        }
        Instant agora = clock.instant();
        if (c.situacao() == Situacao.FALHA) {
            // Registro recusado: o boleto antigo não serve; o título continua e um novo boleto é pedido.
            boolean registroRecusado =
                    c.statusCnabS360() != null && c.statusCnabS360() == PagamentosS360.StatusCnab.REGISTRO_RECUSADO;
            jdbc.sql("update cobranca set situacao = 'PROCESSANDO', falha_motivo = null,"
                            + (registroRecusado ? " boleto_id_externo = null, boleto_solicitado_em = null," : "")
                            + " atualizada_em = :agora, versao = versao + 1 where id = :id")
                    .param("agora", Timestamp.from(agora))
                    .param("id", id)
                    .update();
        }
        registro.evento(id, TipoEvento.NOVA_TENTATIVA, null, ator, agora);
        enviar(id, ator);
    }

    // ------------------------------------------------------------------ manutenção

    /**
     * Cancela a cobrança. Antes, consulta o boleto na Solução 360: com pagamento total ou parcial, recusa e atualiza
     * a cobrança com o que foi pago.
     */
    public void cancelar(long ator, long id, long versao, String motivo) {
        String texto = motivo == null ? "" : motivo.strip();
        if (texto.isEmpty() || texto.length() > 300) {
            throw FalhaFaturas.camposInvalidos(Map.of("motivo", "Informe o motivo (até 300 caracteres)."));
        }
        Cobranca c = exigirVersao(id, versao);
        if (c.situacao() == Situacao.CANCELADA
                || c.situacao() == Situacao.PAGA
                || c.situacao() == Situacao.RENEGOCIADA) {
            throw FalhaFaturas.conflito(
                    "COBRANCA_NAO_CANCELAVEL",
                    "Cobrança " + c.situacao().name().toLowerCase() + " não pode ser cancelada.",
                    null);
        }
        recusarSePaga(c);
        Instant agora = clock.instant();
        if (c.boletoIdExterno() != null) {
            s360.cancelarBoleto(c.boletoIdExterno());
        }
        if (c.tituloIdExterno() != null) {
            s360.cancelarTitulo(c.tituloIdExterno());
        }
        int alterados = jdbc.sql("update cobranca set situacao = 'CANCELADA', observacao = :m, atualizada_em = :agora,"
                        + " versao = versao + 1 where id = :id and versao = :versao")
                .param("m", texto)
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .param("versao", versao)
                .update();
        if (alterados == 0) {
            throw conflitoConcorrente();
        }
        registro.evento(id, TipoEvento.CANCELADA, texto, ator, agora);
    }

    /** Novo vencimento, com a mesma pré-consulta de pagamento do cancelamento. */
    public void alterarVencimento(long ator, long id, long versao, LocalDate novo) {
        if (novo == null || novo.isBefore(LocalDate.now(clock))) {
            throw FalhaFaturas.camposInvalidos(Map.of("vencimento", "Informe um vencimento a partir de hoje."));
        }
        Cobranca c = exigirVersao(id, versao);
        if (c.situacao() != Situacao.AGUARDANDO && c.situacao() != Situacao.VENCIDA) {
            throw FalhaFaturas.conflito(
                    "VENCIMENTO_NAO_ALTERAVEL",
                    "Só cobrança aguardando pagamento ou vencida pode ter o vencimento alterado.",
                    null);
        }
        recusarSePaga(c);
        s360.alterarVencimento(c.tituloIdExterno(), novo);
        Instant agora = clock.instant();
        int alterados = jdbc.sql(
                        "update cobranca set vencimento = :v, situacao = 'AGUARDANDO', vencida_avisada = false,"
                                + " atualizada_em = :agora, versao = versao + 1 where id = :id and versao = :versao")
                .param("v", novo)
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .param("versao", versao)
                .update();
        if (alterados == 0) {
            throw conflitoConcorrente();
        }
        registro.evento(id, TipoEvento.VENCIMENTO_ALTERADO, c.vencimento() + " → " + novo, ator, agora);
    }

    /** Consulta o boleto; havendo pagamento (total ou parcial), concilia e recusa a operação. */
    private void recusarSePaga(Cobranca c) {
        if (c.boletoIdExterno() == null) {
            return;
        }
        Boleto b = s360.boleto(c.boletoIdExterno()).orElse(null);
        boolean pago = b != null
                && ((b.valorPago() != null && b.valorPago().signum() > 0)
                        || Integer.valueOf(PagamentosS360.SituacaoBoleto.BAIXADO)
                                .equals(b.situacao())
                        || Integer.valueOf(PagamentosS360.SituacaoBoleto.BAIXADO_PARCIAL)
                                .equals(b.situacao()));
        if (pago) {
            conciliacao.conciliar(c.id());
            registro.evento(
                    c.id(),
                    TipoEvento.RECUSA_POR_PAGAMENTO,
                    "Operação recusada: o boleto já tem pagamento na Solução 360",
                    null,
                    clock.instant());
            throw FalhaFaturas.conflito(
                    "COBRANCA_COM_PAGAMENTO",
                    "O boleto já tem pagamento registrado na Solução 360; a cobrança foi atualizada e nada foi alterado.",
                    Map.of("cobrancaId", c.id()));
        }
    }

    /** Disponibiliza ao associado (registro dos canais); só com boleto registrado. */
    public void disponibilizar(long ator, long id, List<String> canais) {
        Cobranca c = registro.exigir(id);
        if (!c.registrada() || c.situacao() == Situacao.CANCELADA || c.situacao() == Situacao.FALHA) {
            throw FalhaFaturas.conflito(
                    "COBRANCA_NAO_REGISTRADA",
                    "A cobrança só pode ser disponibilizada depois do registro do boleto e do Pix.",
                    null);
        }
        List<String> validos = canais == null
                ? List.of()
                : canais.stream()
                        .filter(List.of("EMAIL", "WHATSAPP")::contains)
                        .distinct()
                        .toList();
        if (validos.isEmpty()) {
            throw FalhaFaturas.camposInvalidos(Map.of("canais", "Escolha e-mail e/ou WhatsApp."));
        }
        Instant agora = clock.instant();
        jdbc.sql("update cobranca set disponibilizada_em = :agora, disponibilizada_por = :ator, atualizada_em = :agora,"
                        + " versao = versao + 1 where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("ator", ator)
                .param("id", id)
                .update();
        registro.evento(id, TipoEvento.DISPONIBILIZADA, "Canais: " + String.join(", ", validos), ator, agora);
    }

    private Cobranca exigirVersao(long id, long versao) {
        Cobranca c = registro.exigir(id);
        if (c.versao() != versao) {
            throw conflitoConcorrente();
        }
        return c;
    }

    private static FalhaFaturas conflitoConcorrente() {
        return FalhaFaturas.conflito(
                "CONFLITO_CONCORRENTE",
                "A cobrança foi alterada por outra operação. Recarregue e tente de novo.",
                null);
    }

    // ------------------------------------------------------------------ segunda via

    /**
     * Segunda via da fatura de origem: cobrança sem pagamento fica marcada "fatura substituída" (cancelar e emitir
     * de novo é manual); a já paga é mantida e abre pendência de revisão.
     */
    @EventListener
    void faturaSubstituida(FaturaSubstituida evento) {
        jdbc.sql(RegistroCobrancas.SELECT + " where c.fatura_id = :f and c.situacao <> 'CANCELADA'")
                .param("f", evento.faturaAnteriorId())
                .query(RegistroCobrancas::cobranca)
                .list()
                .forEach(c -> {
                    Instant agora = clock.instant();
                    jdbc.sql("update cobranca set fatura_substituida = true, versao = versao + 1 where id = :id")
                            .param("id", c.id())
                            .update();
                    boolean paga = c.situacao() == Situacao.PAGA || c.situacao() == Situacao.PARCIAL;
                    registro.evento(
                            c.id(),
                            TipoEvento.FATURA_SUBSTITUIDA,
                            paga
                                    ? "Segunda via registrada para a fatura de origem; cobrança com pagamento mantida e"
                                            + " enviada para revisão"
                                    : "Segunda via registrada para a fatura de origem; cancele e emita de novo se o"
                                            + " valor mudou",
                            null,
                            agora);
                    if (paga) {
                        pendencias.revisarCobranca(
                                c.associadoId(),
                                c.codigo(),
                                "Revisar cobrança " + c.codigo()
                                        + ": segunda via da fatura de origem depois do pagamento");
                    }
                });
    }
}

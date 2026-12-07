package br.com.emconta.faturamento.faturas;

import br.com.emconta.associados.UnidadesConsumidoras;
import br.com.emconta.associados.UnidadesConsumidoras.ResumoUc;
import br.com.emconta.faturamento.faturas.Faturas.Conferencia;
import br.com.emconta.faturamento.faturas.Faturas.EventoFatura;
import br.com.emconta.faturamento.faturas.Faturas.Fatura;
import br.com.emconta.faturamento.faturas.Faturas.TipoEventoFatura;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Financeiro — Faturas (decisões provisórias de 06/12/2026): a lista geral, o detalhe com as versões, a inserção
 * manual e a conferência separada do processamento.
 *
 * <p>A lista junta três origens numa ordem só (mais recente primeiro): as faturas vigentes, as importações em
 * aberto (ainda sem fatura) e os arquivos de lote que não viraram importação. Cada linha tem duas situações
 * independentes: <b>processamento</b> ({@code ARQUIVO}, {@code MANUAL} ou {@code FALHA}) e <b>conferência</b>
 * ({@code CONFERIDA}, {@code PENDENTE}, {@code DIVERGENCIA} — conflito com fatura registrada ou outra UC no campo — ou
 * {@code UC_NAO_LOCALIZADA}).
 */
@Service
public class FaturasRegistradas {

    public enum Processamento {
        ARQUIVO,
        MANUAL,
        FALHA
    }

    public enum ConferenciaLista {
        CONFERIDA,
        PENDENTE,
        DIVERGENCIA,
        UC_NAO_LOCALIZADA
    }

    public enum TipoLinha {
        FATURA,
        IMPORTACAO,
        ARQUIVO_LOTE
    }

    public record Filtro(
            String busca,
            YearMonth competencia,
            List<Processamento> processamento,
            List<ConferenciaLista> conferencia,
            Long associadoId) {}

    /** Uma linha da lista. Sem UC ({@code ARQUIVO_LOTE}), {@code ucId} e {@code associadoId} são nulos. */
    public record Linha(
            TipoLinha tipo,
            long id,
            Long associadoId,
            Long ucId,
            String competencia,
            BigDecimal valorConta,
            BigDecimal energiaCompensadaKwh,
            Processamento processamento,
            ConferenciaLista conferencia,
            String nomeArquivo,
            Integer versaoDocumento,
            Long importacaoId,
            Long loteId,
            String ucDocumento,
            Instant ocorridoEm) {}

    public record Pagina(Page<Linha> linhas, long total, Map<Long, ResumoUc> ucs) {}

    public record Detalhe(Fatura fatura, ResumoUc uc, List<Fatura> versoes, List<EventoFatura> eventos) {}

    /** Origem de cada campo na inserção manual: o que veio é INFORMADO; o que faltou, NAO_IDENTIFICADO. */
    private static final String UNIAO = "select 'FATURA' tipo, f.id, f.associado_id, f.uc_id,"
            // A competência é ascii na tabela; as outras partes vêm do JSON (utf8mb4).
            + " cast(f.competencia as char(7) character set utf8mb4) competencia,"
            + " f.valor_conta, f.energia_compensada_kwh, f.origem processamento,"
            + " f.conferencia conferencia, i.nome_arquivo, f.versao_documento, f.importacao_id, null lote_id,"
            + " null uc_documento, f.registrada_em ocorrido_em from fatura_concessionaria f"
            + " left join fatura_importacao i on i.id = f.importacao_id where f.vigente"
            + " union all select 'IMPORTACAO', i.id, i.associado_id, i.uc_id,"
            + " coalesce(json_unquote(json_extract(i.dados_conferidos, '$.competencia')),"
            + " json_unquote(json_extract(i.dados_extraidos, '$.competencia'))),"
            + " cast(coalesce(json_unquote(json_extract(i.dados_conferidos, '$.valorConta')),"
            + " json_unquote(json_extract(i.dados_extraidos, '$.valorConta'))) as decimal(12, 2)),"
            + " cast(coalesce(json_unquote(json_extract(i.dados_conferidos, '$.energiaCompensadaKwh')),"
            + " json_unquote(json_extract(i.dados_extraidos, '$.energiaCompensadaKwh'))) as decimal(12, 3)),"
            + " 'ARQUIVO', case when i.situacao = 'EM_CONFLITO' or i.uc_no_documento = 'NAO_ENCONTRADA'"
            + " then 'DIVERGENCIA' else 'PENDENTE' end, i.nome_arquivo, null, i.id, i.lote_id, i.uc_documento,"
            + " i.criado_em from fatura_importacao i where i.situacao in ('AGUARDANDO_CONFERENCIA', 'EM_CONFLITO')"
            + " union all select 'ARQUIVO_LOTE', a.id, null, null, null, null, null,"
            + " case when a.situacao = 'FALHA' then 'FALHA' else 'ARQUIVO' end,"
            + " case when a.situacao = 'FALHA' then 'PENDENTE' else 'UC_NAO_LOCALIZADA' end, a.nome_arquivo, null,"
            + " null, a.lote_id, a.uc_documento, a.atualizado_em from fatura_lote_arquivo a"
            + " where a.situacao in ('UC_NAO_LOCALIZADA', 'FALHA')";

    private final JdbcClient jdbc;
    private final UnidadesConsumidoras ucs;
    private final JsonMapper json;
    private final Clock clock;

    FaturasRegistradas(JdbcClient jdbc, UnidadesConsumidoras ucs, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.ucs = ucs;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Pagina listar(Filtro filtro, int pagina, int tamanho) {
        List<String> condicoes = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        if (filtro.competencia() != null) {
            condicoes.add("x.competencia = :competencia");
            params.put("competencia", filtro.competencia().toString());
        }
        if (filtro.processamento() != null && !filtro.processamento().isEmpty()) {
            condicoes.add("x.processamento in (:processamento)");
            params.put(
                    "processamento",
                    filtro.processamento().stream().map(Enum::name).toList());
        }
        if (filtro.conferencia() != null && !filtro.conferencia().isEmpty()) {
            condicoes.add("x.conferencia in (:conferencia)");
            params.put(
                    "conferencia", filtro.conferencia().stream().map(Enum::name).toList());
        }
        if (filtro.associadoId() != null) {
            condicoes.add("x.associado_id = :associado");
            params.put("associado", filtro.associadoId());
        }
        String termo = filtro.busca() == null ? "" : filtro.busca().strip();
        if (!termo.isEmpty()) {
            // UC e titular são do módulo de associados: a busca passa pela API pública dele.
            List<Long> todas = jdbc.sql("select distinct uc_id from fatura_concessionaria where vigente union"
                            + " select distinct uc_id from fatura_importacao where situacao in"
                            + " ('AGUARDANDO_CONFERENCIA', 'EM_CONFLITO')")
                    .query(Long.class)
                    .list();
            Set<Long> achadas = ucs.filtrar(todas, termo, null);
            String trecho = "%" + termo.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            condicoes.add("(" + (achadas.isEmpty() ? "" : "x.uc_id in (:achadas) or ")
                    + "x.nome_arquivo like :trecho escape '!'"
                    + " or replace(replace(x.uc_documento, '.', ''), '-', '') like :semPontuacao escape '!')");
            if (!achadas.isEmpty()) {
                params.put("achadas", achadas);
            }
            params.put("trecho", trecho);
            params.put("semPontuacao", trecho.replace(".", "").replace("-", ""));
        }
        String where = condicoes.isEmpty() ? "" : " where " + String.join(" and ", condicoes);
        long total = jdbc.sql("select count(*) from (" + UNIAO + ") x" + where)
                .params(params)
                .query(Long.class)
                .single();
        List<Linha> itens = jdbc.sql("select * from (" + UNIAO + ") x" + where
                        + " order by x.ocorrido_em desc, x.tipo, x.id desc limit :limite offset :deslocamento")
                .params(params)
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query((rs, n) -> new Linha(
                        TipoLinha.valueOf(rs.getString("tipo")),
                        rs.getLong("id"),
                        rs.getObject("associado_id", Long.class),
                        rs.getObject("uc_id", Long.class),
                        rs.getString("competencia"),
                        rs.getBigDecimal("valor_conta"),
                        rs.getBigDecimal("energia_compensada_kwh"),
                        Processamento.valueOf(rs.getString("processamento")),
                        ConferenciaLista.valueOf(rs.getString("conferencia")),
                        rs.getString("nome_arquivo"),
                        rs.getObject("versao_documento", Integer.class),
                        rs.getObject("importacao_id", Long.class),
                        rs.getObject("lote_id", Long.class),
                        rs.getString("uc_documento"),
                        rs.getTimestamp("ocorrido_em").toInstant()))
                .list();
        long todas = jdbc.sql("select count(*) from (" + UNIAO + ") x")
                .query(Long.class)
                .single();
        Set<Long> ucIds = new HashSet<>();
        itens.forEach(l -> {
            if (l.ucId() != null) {
                ucIds.add(l.ucId());
            }
        });
        Map<Long, ResumoUc> porId = new LinkedHashMap<>();
        ucs.porIds(ucIds).forEach(u -> porId.put(u.id(), u));
        return new Pagina(new PageImpl<>(itens, PageRequest.of(pagina, tamanho), total), todas, porId);
    }

    @Transactional(readOnly = true)
    public Detalhe detalhe(long id) {
        Fatura fatura = fatura(id);
        ResumoUc uc = ucs.obter(fatura.ucId()).orElseThrow(FaturasRegistradas::naoEncontrada);
        List<Fatura> versoes = jdbc.sql(ConsultaFaturas.SELECT_FATURA
                        + " where f.uc_id = :uc and f.competencia = :competencia order by f.versao_documento desc")
                .param("uc", fatura.ucId())
                .param("competencia", fatura.competencia().toString())
                .query((rs, n) -> ConsultaFaturas.fatura(rs, json))
                .list();
        List<EventoFatura> eventos = jdbc.sql("select tipo, ocorrido_em, autor_usuario_id from fatura_registro_evento"
                        + " where fatura_id = :id order by ocorrido_em, id")
                .param("id", id)
                .query((rs, n) -> new EventoFatura(
                        TipoEventoFatura.valueOf(rs.getString(1)),
                        rs.getTimestamp(2).toInstant(),
                        rs.getLong(3)))
                .list();
        return new Detalhe(fatura, uc, versoes, eventos);
    }

    private Fatura fatura(long id) {
        return jdbc.sql(ConsultaFaturas.SELECT_FATURA + " where f.id = :id")
                .param("id", id)
                .query((rs, n) -> ConsultaFaturas.fatura(rs, json))
                .optional()
                .orElseThrow(FaturasRegistradas::naoEncontrada);
    }

    /**
     * Inserção manual (MN-01 a MN-03) numa UC cadastrada, sem arquivo. Sem energia compensada, a conferência fica
     * PENDENTE (dado ausente não vira zero); com ela, quem digitou conferiu. Já existindo fatura vigente para a UC e
     * competência, nada é gravado: a segunda via só entra por arquivo (decisão provisória).
     */
    @Transactional
    public long inserirManual(long ator, long ucId, DadosFatura dados) {
        ResumoUc uc = ucs.travar(ucId)
                .orElseThrow(
                        () -> FalhaFaturas.naoEncontrado("UC_NAO_ENCONTRADA", "Unidade consumidora não encontrada."));
        ConsultaFaturas.daCompetencia(jdbc, json, ucId, dados.competencia()).ifPresent(existente -> {
            throw FalhaFaturas.conflito(
                    "FATURA_JA_REGISTRADA",
                    "Já existe a fatura " + existente.identificador() + " desta UC e competência. Nada foi gravado.",
                    Map.of("faturaId", existente.id()));
        });
        Map<String, Faturas.Origem> origem = new LinkedHashMap<>(dados.origemDiante(null));
        origem.put("numeroUc", Faturas.Origem.INFORMADO);
        boolean conferida = dados.energiaCompensadaKwh() != null;
        Instant agora = clock.instant();
        org.springframework.jdbc.support.GeneratedKeyHolder chave =
                new org.springframework.jdbc.support.GeneratedKeyHolder();
        try {
            jdbc.sql("insert into fatura_concessionaria (uc_id, associado_id, origem, concessionaria, competencia,"
                            + " conferencia, conferida_em, conferida_por, valor_conta, vencimento, leitura_inicio,"
                            + " leitura_fim, consumo_kwh, energia_compensada_kwh, tarifa_kwh, origem_dados, registrada_em,"
                            + " registrada_por) values (:uc, :associado, 'MANUAL', :concessionaria, :competencia,"
                            + " :conferencia, :conferidaEm, :conferidaPor, :valor, :vencimento, :inicio, :fim, :consumo,"
                            + " :compensada, :tarifa, :origem, :agora, :ator)")
                    .param("uc", uc.id())
                    .param("associado", uc.associadoId())
                    .param("concessionaria", uc.concessionaria())
                    .param("competencia", dados.competencia().toString())
                    .param("conferencia", conferida ? "CONFERIDA" : "PENDENTE")
                    .param("conferidaEm", conferida ? Timestamp.from(agora) : null)
                    .param("conferidaPor", conferida ? ator : null)
                    .param("valor", dados.valorConta())
                    .param("vencimento", dados.vencimento())
                    .param("inicio", dados.leituraInicio())
                    .param("fim", dados.leituraFim())
                    .param("consumo", dados.consumoKwh())
                    .param("compensada", dados.energiaCompensadaKwh())
                    .param("tarifa", dados.tarifaKwh())
                    .param("origem", json.writeValueAsString(origem))
                    .param("agora", Timestamp.from(agora))
                    .param("ator", ator)
                    .update(chave);
        } catch (DuplicateKeyException e) {
            throw FalhaFaturas.conflitoConcorrente();
        }
        long id = chave.getKey().longValue();
        ImportacoesFatura.eventoFatura(jdbc, id, TipoEventoFatura.INSERIDA_MANUALMENTE, ator, agora);
        if (conferida) {
            ImportacoesFatura.eventoFatura(jdbc, id, TipoEventoFatura.CONFERIDA, ator, agora);
        }
        return id;
    }

    /**
     * Conferência separada (decisão provisória): a fatura PENDENTE (segunda via ou manual incompleta) passa a
     * CONFERIDA por quem tem {@code faturas-concessionaria:conferir}. Os dados não mudam aqui.
     */
    @Transactional
    public void conferir(long ator, long id, long versao) {
        Fatura fatura = jdbc.sql(ConsultaFaturas.SELECT_FATURA + " where f.id = :id for update of f")
                .param("id", id)
                .query((rs, n) -> ConsultaFaturas.fatura(rs, json))
                .optional()
                .orElseThrow(FaturasRegistradas::naoEncontrada);
        if (fatura.versao() != versao) {
            throw FalhaFaturas.conflitoConcorrente();
        }
        if (!fatura.vigente()) {
            throw FalhaFaturas.conflito(
                    "FATURA_SUBSTITUIDA", "Esta versão foi substituída por uma segunda via; confira a vigente.", null);
        }
        if (fatura.conferencia() == Conferencia.CONFERIDA) {
            throw FalhaFaturas.conflito("FATURA_JA_CONFERIDA", "Esta fatura já foi conferida.", null);
        }
        Instant agora = clock.instant();
        jdbc.sql("update fatura_concessionaria set conferencia = 'CONFERIDA', conferida_em = :agora,"
                        + " conferida_por = :ator, versao = versao + 1 where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("ator", ator)
                .param("id", id)
                .update();
        ImportacoesFatura.eventoFatura(jdbc, id, TipoEventoFatura.CONFERIDA, ator, agora);
    }

    private static FalhaFaturas naoEncontrada() {
        return FalhaFaturas.naoEncontrado("FATURA_NAO_ENCONTRADA", "Fatura não encontrada.");
    }
}

package br.com.emconta.atendimento.nucleo;

import br.com.emconta.acesso.Autoria;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Indicadores do Dashboard do atendimento, calculados das tabelas {@code atd_*} (nada é gravado à parte).
 *
 * <p>Definições (decisão de 05/12/2026, para poder mudar depois num lugar só):
 *
 * <ul>
 *   <li><b>Entrada na fila</b>: o fim da triagem quando houve triagem ({@code atd_triagem.concluida_em}); sem
 *       triagem, o início do atendimento ({@code iniciado_em}).
 *   <li><b>Primeira atribuição</b>: o primeiro evento {@code ASSUMIDO} ou {@code TRANSFERIDO} do atendimento.
 *       Devolver à fila não apaga a primeira atribuição.
 *   <li><b>Espera</b>: da entrada na fila até a primeira atribuição. Na fila agora: da entrada até o instante da
 *       consulta.
 *   <li><b>Primeira resposta</b>: da primeira atribuição até a primeira mensagem do atendente ({@code SAIDA},
 *       origem {@code ATENDENTE}) depois dela. Avisos automáticos e a triagem não contam.
 *   <li><b>Resposta média</b> (decisão provisória de 06/12/2026): média dos intervalos entre cada mensagem do
 *       cliente ({@code ENTRADA}) recebida depois da primeira atribuição e a próxima mensagem do atendente. Mensagens
 *       seguidas do cliente contam cada uma; mensagem sem resposta até o encerramento não entra. A média do período
 *       junta os intervalos de todos os atendimentos (não é média de médias).
 *   <li><b>Duração</b>: da primeira atribuição até o encerramento.
 *   <li><b>Tempo corrido</b>, em segundos, sem horário comercial nem dias úteis.
 *   <li><b>Período</b>: atendimentos <b>encerrados</b> em {@code [desde, ate)}; dias no fuso de negócio
 *       ({@code emconta.negocio.fuso}). "Por hora" usa a hora de abertura nesse fuso.
 *   <li><b>Atendente</b> do desempenho: o responsável no encerramento ({@code encerrado_por}).
 * </ul>
 *
 * Médias ignoram os atendimentos sem o dado (ex.: encerrado sem nenhuma resposta não entra na média da
 * primeira resposta). A presença da equipe inclui "Ocupado".
 */
@Component
public class IndicadoresAtendimento {

    public record Contagem(Long id, String nome, long quantidade) {}

    public record Tempos(Long esperaMedia, Long primeiraRespostaMedia, Long respostaMedia, Long duracaoMedia) {}

    public record Atendente(long id, String nome, String presenca, long emAndamento, Instant maisAntigoDesde) {}

    public record NaFila(long atendimentoId, String contato, String setor, long esperaSegundos) {}

    public record AoVivo(
            Instant calculadoEm,
            long emEspera,
            long emAndamento,
            Long esperaMedia,
            Long esperaMaxima,
            Tempos hoje,
            List<Contagem> esperaPorSetor,
            List<Contagem> andamentoPorSetor,
            List<Contagem> abertosPorEtiqueta,
            long[] abertosHojePorHora,
            List<Atendente> equipe,
            List<NaFila> maiorEspera) {}

    public record Desempenho(long atendenteId, String nome, long finalizados, Tempos tempos) {}

    public record Periodo(
            LocalDate de,
            LocalDate ate,
            long finalizados,
            Tempos tempos,
            long[] finalizadosPorHoraDeAbertura,
            List<Contagem> porSetor,
            List<Contagem> porEtiqueta,
            List<Desempenho> desempenho) {}

    /** Um atendimento encerrado com os instantes já resolvidos. */
    private record Linha(
            long id,
            Long setorId,
            Long atendente,
            Instant iniciado,
            Instant entrada,
            Instant atribuicao,
            Instant primeiraResposta,
            Instant encerrado,
            long respostaSoma,
            long respostaQuantidade) {

        Long espera() {
            return segundos(entrada, atribuicao);
        }

        Long resposta() {
            return segundos(atribuicao, primeiraResposta);
        }

        Long duracao() {
            return segundos(atribuicao, encerrado);
        }
    }

    /** Período máximo de uma consulta, para a conta continuar barata. */
    static final long DIAS_MAXIMOS = 366;

    private static final String ENTRADA = "coalesce(t.concluida_em, a.iniciado_em)";
    /** Mensagens do cliente depois da atribuição que tiveram resposta do atendente (resposta média). */
    private static final String RESPOSTA =
            "from atd_mensagem c where c.atendimento_id = x.id and c.direcao = 'ENTRADA' and c.criado_em >= x.atribuicao and exists (select 1 from atd_mensagem r where r.atendimento_id = x.id and r.direcao = 'SAIDA' and r.origem = 'ATENDENTE' and r.criado_em > c.criado_em)";

    private static final String ATRIBUICAO =
            "(select min(e.ocorrido_em) from atd_evento e where e.atendimento_id = a.id"
                    + " and e.tipo in ('ASSUMIDO', 'TRANSFERIDO'))";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final ZoneId fuso;
    private final Autoria autoria;

    IndicadoresAtendimento(JdbcClient jdbc, Clock clock, ConsultaAtendimento consulta, Autoria autoria) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.fuso = consulta.fuso();
        this.autoria = autoria;
    }

    public ZoneId fuso() {
        return fuso;
    }

    @Transactional(readOnly = true)
    public AoVivo aoVivo(Long setorId) {
        Instant agora = clock.instant();
        LocalDate hoje = agora.atZone(fuso).toLocalDate();
        Map<String, Object> params = new HashMap<>();
        String setor = filtroSetor(setorId, params);

        List<Instant> entradas = jdbc.sql("select " + ENTRADA + " as entrada from atd_atendimento a"
                        + " left join atd_triagem t on t.atendimento_id = a.id"
                        + " where a.situacao = 'AGUARDANDO' and (t.atendimento_id is null or t.concluida_em is not null)"
                        + setor)
                .params(params)
                .query((rs, linha) -> rs.getTimestamp("entrada").toInstant())
                .list();
        long emAndamento = jdbc.sql(
                        "select count(*) from atd_atendimento a where a.situacao = 'EM_ATENDIMENTO'" + setor)
                .params(params)
                .query(Long.class)
                .single();
        List<Long> esperas = entradas.stream()
                .map(e -> Math.max(0, Duration.between(e, agora).toSeconds()))
                .toList();

        long[] porHora = new long[24];
        jdbc.sql("select a.iniciado_em from atd_atendimento a where a.iniciado_em >= :de and a.iniciado_em < :ate"
                        + setor)
                .params(params)
                .param("de", Timestamp.from(inicio(hoje)))
                .param("ate", Timestamp.from(inicio(hoje.plusDays(1))))
                .query((rs, linha) -> rs.getTimestamp("iniciado_em").toInstant())
                .list()
                .forEach(i -> porHora[i.atZone(fuso).getHour()]++);

        List<NaFila> maiorEspera = jdbc.sql("select a.id, c.nome_perfil, c.wa_id, s.nome as setor, " + ENTRADA
                        + " as entrada from atd_atendimento a join atd_conversa v on v.id = a.conversa_id"
                        + " join atd_contato c on c.id = v.contato_id left join atd_setor s on s.id = a.setor_id"
                        + " left join atd_triagem t on t.atendimento_id = a.id"
                        + " where a.situacao = 'AGUARDANDO' and (t.atendimento_id is null or t.concluida_em is not null)"
                        + setor + " order by entrada, a.id limit 5")
                .params(params)
                .query((rs, linha) -> new NaFila(
                        rs.getLong("id"),
                        rs.getString("nome_perfil") != null ? rs.getString("nome_perfil") : rs.getString("wa_id"),
                        rs.getString("setor"),
                        Math.max(
                                0,
                                Duration.between(rs.getTimestamp("entrada").toInstant(), agora)
                                        .toSeconds())))
                .list();

        List<Linha> encerradosHoje = encerrados(inicio(hoje), inicio(hoje.plusDays(1)), setorId);
        return new AoVivo(
                agora,
                entradas.size(),
                emAndamento,
                media(esperas),
                esperas.stream().max(Long::compare).orElse(null),
                tempos(encerradosHoje),
                porSetor(
                        "a.situacao = 'AGUARDANDO' and (t.atendimento_id is null or t.concluida_em is not null)",
                        setorId),
                porSetor("a.situacao = 'EM_ATENDIMENTO'", setorId),
                porEtiquetaAbertos(setorId),
                porHora,
                equipe(setorId),
                maiorEspera);
    }

    @Transactional(readOnly = true)
    public Periodo periodo(LocalDate de, LocalDate ate, Long setorId) {
        if (ate.isBefore(de) || java.time.temporal.ChronoUnit.DAYS.between(de, ate) >= DIAS_MAXIMOS) {
            throw FalhaAtendimento.campoInvalido(
                    "ate", "Escolha um período de até 366 dias, com o fim depois do início.");
        }
        List<Linha> linhas = encerrados(inicio(de), inicio(ate.plusDays(1)), setorId);
        long[] porHora = new long[24];
        linhas.forEach(l -> porHora[l.iniciado().atZone(fuso).getHour()]++);

        Map<Long, List<Linha>> porAtendente = linhas.stream()
                .filter(l -> l.atendente() != null)
                .collect(Collectors.groupingBy(Linha::atendente, LinkedHashMap::new, Collectors.toList()));
        Map<Long, String> nomes = autoria.nomes(porAtendente.keySet());
        List<Desempenho> desempenho = porAtendente.entrySet().stream()
                .map(e -> new Desempenho(
                        e.getKey(),
                        nomes.getOrDefault(e.getKey(), "Usuário removido"),
                        e.getValue().size(),
                        tempos(e.getValue())))
                .sorted(Comparator.comparingLong(Desempenho::finalizados)
                        .reversed()
                        .thenComparing(Desempenho::nome))
                .toList();

        Map<Long, Long> contagemSetor = linhas.stream()
                .collect(Collectors.groupingBy(
                        l -> l.setorId() == null ? 0L : l.setorId(), LinkedHashMap::new, Collectors.counting()));
        Map<Long, String> setores = nomesSetores();
        List<Contagem> porSetor = contagemSetor.entrySet().stream()
                .map(e -> new Contagem(
                        e.getKey() == 0 ? null : e.getKey(),
                        e.getKey() == 0 ? null : setores.get(e.getKey()),
                        e.getValue()))
                .sorted(Comparator.comparingLong(Contagem::quantidade).reversed())
                .toList();

        return new Periodo(
                de, ate, linhas.size(), tempos(linhas), porHora, porSetor, porEtiquetaEncerrados(linhas), desempenho);
    }

    // ------------------------------------------------------------------ apoio

    private List<Linha> encerrados(Instant desde, Instant ate, Long setorId) {
        Map<String, Object> params = new HashMap<>();
        String setor = filtroSetor(setorId, params);
        return jdbc.sql("select x.*, (select min(m.criado_em) from atd_mensagem m where m.atendimento_id = x.id"
                        + " and m.direcao = 'SAIDA' and m.origem = 'ATENDENTE' and m.criado_em >= x.atribuicao)"
                        + " as primeira_resposta, (select coalesce(sum(timestampdiff(SECOND, c.criado_em,"
                        + " (select min(r.criado_em) from atd_mensagem r where r.atendimento_id = x.id"
                        + " and r.direcao = 'SAIDA' and r.origem = 'ATENDENTE' and r.criado_em > c.criado_em))), 0) "
                        + RESPOSTA + ") as resposta_soma, (select count(*) " + RESPOSTA + ") as resposta_quantidade"
                        + " from (select a.id, a.setor_id, a.encerrado_por, a.iniciado_em,"
                        + " a.encerrado_em, " + ENTRADA + " as entrada, " + ATRIBUICAO + " as atribuicao"
                        + " from atd_atendimento a left join atd_triagem t on t.atendimento_id = a.id"
                        + " where a.situacao = 'ENCERRADO' and a.encerrado_em >= :desde and a.encerrado_em < :ate"
                        + setor + ") x")
                .params(params)
                .param("desde", Timestamp.from(desde))
                .param("ate", Timestamp.from(ate))
                .query((rs, linha) -> new Linha(
                        rs.getLong("id"),
                        (Long) rs.getObject("setor_id", Long.class),
                        (Long) rs.getObject("encerrado_por", Long.class),
                        rs.getTimestamp("iniciado_em").toInstant(),
                        instante(rs.getTimestamp("entrada")),
                        instante(rs.getTimestamp("atribuicao")),
                        instante(rs.getTimestamp("primeira_resposta")),
                        rs.getTimestamp("encerrado_em").toInstant(),
                        rs.getLong("resposta_soma"),
                        rs.getLong("resposta_quantidade")))
                .list();
    }

    private List<Contagem> porSetor(String condicao, Long setorId) {
        Map<String, Object> params = new HashMap<>();
        String setor = filtroSetor(setorId, params);
        return jdbc.sql("select a.setor_id, s.nome, count(*) as quantidade from atd_atendimento a"
                        + " left join atd_setor s on s.id = a.setor_id"
                        + " left join atd_triagem t on t.atendimento_id = a.id where " + condicao + setor
                        + " group by a.setor_id, s.nome order by quantidade desc, s.nome")
                .params(params)
                .query((rs, linha) -> new Contagem(
                        (Long) rs.getObject("setor_id", Long.class), rs.getString("nome"), rs.getLong("quantidade")))
                .list();
    }

    private List<Contagem> porEtiquetaAbertos(Long setorId) {
        Map<String, Object> params = new HashMap<>();
        String setor = filtroSetor(setorId, params);
        return jdbc.sql("select g.id, g.nome, count(*) as quantidade from atd_atendimento_etiqueta ae"
                        + " join atd_etiqueta g on g.id = ae.etiqueta_id join atd_atendimento a on a.id = ae.atendimento_id"
                        + " where a.situacao <> 'ENCERRADO'" + setor
                        + " group by g.id, g.nome order by quantidade desc, g.nome")
                .params(params)
                .query((rs, linha) -> new Contagem(rs.getLong("id"), rs.getString("nome"), rs.getLong("quantidade")))
                .list();
    }

    private List<Contagem> porEtiquetaEncerrados(List<Linha> linhas) {
        if (linhas.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("select g.id, g.nome, count(*) as quantidade from atd_atendimento_etiqueta ae"
                        + " join atd_etiqueta g on g.id = ae.etiqueta_id where ae.atendimento_id in (:ids)"
                        + " group by g.id, g.nome order by quantidade desc, g.nome")
                .param("ids", linhas.stream().map(Linha::id).toList())
                .query((rs, linha) -> new Contagem(rs.getLong("id"), rs.getString("nome"), rs.getLong("quantidade")))
                .list();
    }

    /** Quem pode responder, com a presença e os atendimentos em andamento (mais antigo primeiro). */
    private List<Atendente> equipe(Long setorId) {
        Map<String, Object> params = new HashMap<>();
        String setor = filtroSetor(setorId, params);
        Map<Long, long[]> andamento = new HashMap<>();
        Map<Long, Instant> maisAntigo = new HashMap<>();
        jdbc.sql("select a.responsavel_id, count(*) as quantidade, min(a.assumido_em) as desde from atd_atendimento a"
                        + " where a.situacao = 'EM_ATENDIMENTO'" + setor + " group by a.responsavel_id")
                .params(params)
                .query((rs, linha) -> {
                    long id = rs.getLong("responsavel_id");
                    andamento.put(id, new long[] {rs.getLong("quantidade")});
                    maisAntigo.put(id, instante(rs.getTimestamp("desde")));
                    return id;
                })
                .list();
        Map<Long, String> presencas = jdbc
                .sql("select usuario_id, situacao from atd_presenca")
                .query((rs, linha) -> Map.entry(rs.getLong("usuario_id"), rs.getString("situacao")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        List<Atendente> equipe = new ArrayList<>();
        for (Autoria.UsuarioResumo u : autoria.ativosComPermissao("atendimento:responder")) {
            equipe.add(new Atendente(
                    u.id(),
                    u.nome(),
                    presencas.getOrDefault(u.id(), "AUSENTE"),
                    andamento.getOrDefault(u.id(), new long[] {0})[0],
                    maisAntigo.get(u.id())));
        }
        equipe.sort(Comparator.comparingLong(Atendente::emAndamento).reversed().thenComparing(Atendente::nome));
        return equipe;
    }

    private Map<Long, String> nomesSetores() {
        return jdbc
                .sql("select id, nome from atd_setor")
                .query((rs, linha) -> Map.entry(rs.getLong("id"), rs.getString("nome")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private static Tempos tempos(List<Linha> linhas) {
        long soma = linhas.stream().mapToLong(Linha::respostaSoma).sum();
        long quantidade = linhas.stream().mapToLong(Linha::respostaQuantidade).sum();
        return new Tempos(
                media(linhas, Linha::espera),
                media(linhas, Linha::resposta),
                quantidade == 0 ? null : Math.round((double) soma / quantidade),
                media(linhas, Linha::duracao));
    }

    private static Long media(List<Linha> linhas, Function<Linha, Long> valor) {
        return media(linhas.stream().map(valor).filter(v -> v != null).toList());
    }

    private static Long media(List<Long> valores) {
        return valores.isEmpty()
                ? null
                : Math.round(
                        valores.stream().mapToLong(Long::longValue).average().orElse(0));
    }

    private static Long segundos(Instant de, Instant ate) {
        return de == null || ate == null
                ? null
                : Math.max(0, Duration.between(de, ate).toSeconds());
    }

    private static Instant instante(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private Instant inicio(LocalDate dia) {
        return dia.atStartOfDay(fuso).toInstant();
    }

    private static String filtroSetor(Long setorId, Map<String, Object> params) {
        if (setorId == null) {
            return "";
        }
        params.put("setor", setorId);
        return " and a.setor_id = :setor";
    }
}

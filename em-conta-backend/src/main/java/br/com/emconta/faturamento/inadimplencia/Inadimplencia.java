package br.com.emconta.faturamento.inadimplencia;

import br.com.emconta.acesso.Autoria;
import br.com.emconta.associados.InadimplenciaAssociados;
import br.com.emconta.associados.MarcaNegativacao;
import br.com.emconta.configuracoes.CalendarioDiasUteis;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Acompanhamento de inadimplência (quadro do Financeiro). Um caso por associado com cobrança vencida (Em Conta e
 * histórica do GDASH), numa das colunas da régua ({@link Regua}). Regras do plano aprovado em 11/12/2026:
 *
 * <ul>
 *   <li><b>Entrada automática</b> ({@link #sincronizar}): o associado que passa a ter cobrança vencida ganha um caso,
 *       na coluna da marca de negativação (SCPC, protesto, cobrança judicial) ou na sugerida pelos dias. Enquanto o
 *       caso está aberto (inclusive "Em acordo"), a sincronização não cria outro nem o move: só atualiza o D.
 *   <li><b>Saída automática</b>: sem cobrança vencida, o caso fica "Regularizado". Se o associado está protestado ou
 *       negativado, abre a pendência "retirar protesto/negativação" com prazo de 5 dias úteis.
 *   <li><b>Movimento à mão</b> ({@link #mover}): voltar exige justificativa (vai para o relatório de revisão); entrar
 *       numa coluna de ação exige registrar a ação; "Negativado" aplica a marca Descadastrar com o motivo
 *       inadimplência; "Em acordo" registra as parcelas, com um lembrete por parcela; "Prescrito" exige confirmação e,
 *       com protesto ou negativação, abre a pendência de retirada.
 *   <li><b>Contatar hoje</b>: só em dia útil, nos casos das colunas 1 a 6 sem contato registrado no dia.
 * </ul>
 */
@Service
public class Inadimplencia {

    static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");
    static final int PRAZO_RETIRADA_DIAS_UTEIS = 5;
    static final int MINIMO_JUSTIFICATIVA = 10;
    static final int MAXIMO_TEXTO = 500;
    static final int MAXIMO_PARCELAS = 60;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public enum Situacao {
        ABERTO,
        REGULARIZADO
    }

    public enum Origem {
        EM_CONTA,
        GDASH
    }

    public enum TipoEvento {
        ENTRADA,
        REGULARIZADO,
        MOVIMENTO,
        CONTATO,
        ACAO,
        RESPONSAVEL,
        PARCELA_PAGA
    }

    public enum Canal {
        EMAIL,
        WHATSAPP,
        TELEFONE,
        CARTA_AR,
        PRESENCIAL
    }

    public enum TipoContato {
        COBRANCA_DIARIA,
        AVISO_PROTESTO,
        AVISO_NEGATIVACAO,
        AVISO_RESCISAO,
        AVISO_JUDICIALIZACAO
    }

    public enum Resultado {
        SEM_RESPOSTA,
        PROMESSA_PAGAMENTO,
        RECUSOU,
        CONTATO_INVALIDO,
        PAGOU,
        OUTRO,
        /** E-mail de aviso enviado pelo sistema (etapa 5). */
        AVISO_ENVIADO
    }

    public enum TipoAcao {
        PROTESTO,
        RETIRADA_PROTESTO,
        NEGATIVACAO_SCPC,
        RETIRADA_NEGATIVACAO,
        EXCLUSAO_USINA,
        RESCISAO_CONTRATO,
        AJUIZAMENTO,
        /** Só pelo movimento para "Em acordo" (com as parcelas). */
        ACORDO,
        /** Só pelo movimento confirmado para "Prescrito". */
        PRESCRICAO,
        OUTRO
    }

    public enum TipoLembrete {
        PROMESSA,
        PARCELA
    }

    // ------------------------------------------------------------------ registros

    public record CobrancaVencida(
            Origem origem,
            long id,
            String referencia,
            String competencia,
            LocalDate vencimento,
            BigDecimal valor,
            long dias) {}

    public record Usina(long id, String nome) {}

    public record Cartao(
            long id,
            long associadoId,
            String associadoNome,
            List<String> ucs,
            Long instituicaoId,
            String instituicaoNome,
            List<Usina> usinas,
            Situacao situacao,
            Coluna coluna,
            Instant colunaDesde,
            Instant abertoEm,
            Coluna colunaSugerida,
            boolean atrasadoNaRegua,
            LocalDate vencimentoReferencia,
            long dias,
            BigDecimal totalVencido,
            BigDecimal totalEmConta,
            BigDecimal totalGdash,
            int quantidadeCobrancas,
            Long responsavelId,
            Instant ultimoContatoEm,
            Canal ultimoContatoCanal,
            LocalDate proximoLembrete,
            TipoLembrete proximoLembreteTipo,
            boolean contatarHoje,
            boolean promessaPendente,
            boolean promessaVencida,
            boolean acordoEmAtraso,
            List<MarcaNegativacao> marcas,
            long versao) {

        boolean temOrigem(Origem origem) {
            return origem == Origem.EM_CONTA ? totalEmConta.signum() > 0 : totalGdash.signum() > 0;
        }
    }

    public record TotalColuna(Coluna coluna, long quantidade, BigDecimal valor) {}

    public record Quadro(LocalDate hoje, boolean diaUtil, List<Cartao> cartoes, List<TotalColuna> totais) {}

    /** Recortes do quadro; todos opcionais. {@code semResponsavel} ignora {@code responsavelId}. */
    public record Filtro(
            String busca,
            Long instituicaoId,
            Long usinaId,
            Long responsavelId,
            boolean semResponsavel,
            Long diasMinimo,
            Long diasMaximo,
            BigDecimal valorMinimo,
            BigDecimal valorMaximo,
            boolean contatarHoje,
            boolean promessaVencida,
            boolean atrasadosNaRegua,
            boolean acordoEmAtraso,
            Origem origem) {

        public static Filtro vazio() {
            return new Filtro(null, null, null, null, false, null, null, null, null, false, false, false, false, null);
        }
    }

    public record Evento(
            long id,
            TipoEvento tipo,
            Coluna colunaDe,
            Coluna colunaPara,
            boolean retrocesso,
            Canal canal,
            TipoContato tipoContato,
            Resultado resultado,
            TipoAcao acao,
            LocalDate dataReferencia,
            String protocolo,
            BigDecimal valor,
            String detalhe,
            Long autorId,
            Instant ocorridoEm,
            Instant registradoEm) {}

    public record Parcela(long id, int numero, LocalDate vencimento, BigDecimal valor, LocalDate pagaEm) {}

    public record Lembrete(long id, TipoLembrete tipo, LocalDate data, BigDecimal valor, Long parcelaId) {}

    public record Detalhe(
            Cartao cartao,
            List<CobrancaVencida> cobrancas,
            List<Evento> eventos,
            List<Parcela> parcelas,
            List<Lembrete> lembretes) {}

    /** A ação registrada ao entrar numa coluna de ação, ou avulsa. */
    public record AcaoInformada(LocalDate data, String protocolo, BigDecimal custo, String observacao) {}

    public record ParcelaInformada(LocalDate vencimento, BigDecimal valor) {}

    public record Movimento(
            Coluna destino,
            String justificativa,
            AcaoInformada acao,
            List<ParcelaInformada> parcelas,
            boolean confirmarPrescricao) {}

    public record Contato(
            Instant ocorridoEm,
            Canal canal,
            TipoContato tipo,
            Resultado resultado,
            LocalDate promessaData,
            BigDecimal promessaValor,
            String observacao) {}

    // ------------------------------------------------------------------ dependências

    private final JdbcClient jdbc;
    private final InadimplenciaAssociados associados;
    private final CalendarioDiasUteis calendario;
    private final Autoria autoria;
    private final Clock clock;

    Inadimplencia(
            JdbcClient jdbc,
            InadimplenciaAssociados associados,
            CalendarioDiasUteis calendario,
            Autoria autoria,
            Clock clock) {
        this.jdbc = jdbc;
        this.associados = associados;
        this.calendario = calendario;
        this.autoria = autoria;
        this.clock = clock;
    }

    LocalDate hoje() {
        return LocalDate.now(clock.withZone(FUSO));
    }

    // ------------------------------------------------------------------ sincronização

    public record Sincronizacao(int abertos, int atualizados, int regularizados) {}

    /**
     * Confere todos os associados: abre o caso de quem passou a ter cobrança vencida, atualiza o D dos abertos e
     * regulariza os que não têm mais cobrança vencida. Não move caso nenhum de coluna.
     */
    @Transactional
    public Sincronizacao sincronizar() {
        LocalDate hoje = hoje();
        Map<Long, LocalDate> referencia = new HashMap<>();
        for (CobrancaVencidaDe c : vencidas(null, hoje)) {
            referencia.merge(c.associadoId(), c.vencimento(), (a, b) -> a.isBefore(b) ? a : b);
        }
        Map<Long, long[]> abertos = new HashMap<>();
        Map<Long, LocalDate> referenciaAtual = new HashMap<>();
        jdbc.sql("select id, associado_id, vencimento_referencia from inad_caso where situacao = 'ABERTO'")
                .query((rs, n) -> {
                    abertos.put(rs.getLong(2), new long[] {rs.getLong(1)});
                    return referenciaAtual.put(rs.getLong(2), rs.getDate(3).toLocalDate());
                })
                .list();
        Instant agora = clock.instant();
        int novos = 0;
        int atualizados = 0;
        int regularizados = 0;
        for (Map.Entry<Long, LocalDate> e : referencia.entrySet()) {
            long associado = e.getKey();
            if (!abertos.containsKey(associado)) {
                if (abrir(associado, e.getValue(), hoje, agora)) {
                    novos++;
                }
            } else if (!e.getValue().equals(referenciaAtual.get(associado))) {
                jdbc.sql("update inad_caso set vencimento_referencia = :d where id = :id")
                        .param("d", e.getValue())
                        .param("id", abertos.get(associado)[0])
                        .update();
                atualizados++;
            }
        }
        for (Map.Entry<Long, long[]> e : abertos.entrySet()) {
            if (!referencia.containsKey(e.getKey())) {
                regularizar(e.getValue()[0], e.getKey(), hoje, agora);
                regularizados++;
            }
        }
        corrigirEntradasSemMarca(hoje, agora);
        return new Sincronizacao(novos, atualizados, regularizados);
    }

    /**
     * Correção de 11/12/2026: casos que entraram sozinhos, sem marca, numa coluna de ação (regra anterior) voltam para
     * a coluna de aviso que os dias permitem, com o registro no histórico. Só os que não tiveram movimento nem ação
     * registrada por uma pessoa; os demais ficam como estão. Idempotente.
     */
    private int corrigirEntradasSemMarca(LocalDate hoje, Instant agora) {
        List<Object[]> casos = jdbc.sql("select c.id, c.coluna, c.vencimento_referencia from inad_caso c"
                        + " where c.situacao = 'ABERTO' and c.coluna in ('PROTESTADO', 'NEGATIVADO', 'COBRANCA_JUDICIAL')"
                        + " and exists (select 1 from inad_evento e where e.caso_id = c.id and e.tipo = 'ENTRADA'"
                        + "  and e.detalhe like 'Cobrança vencida desde%')"
                        + " and not exists (select 1 from inad_evento e where e.caso_id = c.id"
                        + "  and e.tipo in ('MOVIMENTO', 'ACAO'))")
                .query((rs, n) -> new Object[] {
                    rs.getLong(1),
                    Coluna.valueOf(rs.getString(2)),
                    rs.getDate(3).toLocalDate()
                })
                .list();
        for (Object[] c : casos) {
            long id = (Long) c[0];
            Coluna de = (Coluna) c[1];
            long dias = ChronoUnit.DAYS.between((LocalDate) c[2], hoje);
            Coluna para = Regua.avisoPelosDias(dias);
            jdbc.sql("update inad_caso set coluna = :c, coluna_desde = :agora, versao = versao + 1 where id = :id")
                    .param("c", para.name())
                    .param("agora", Timestamp.from(agora))
                    .param("id", id)
                    .update();
            evento(
                    id,
                    TipoEvento.MOVIMENTO,
                    de,
                    para,
                    false,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "Correção da entrada automática: sem marca do GDASH e sem ação registrada, o caso não fica numa"
                            + " coluna de ação; o selo \"atrasado na régua\" aponta "
                            + Regua.sugerida(dias).rotulo()
                            + ".",
                    null,
                    agora);
        }
        return casos.size();
    }

    private boolean abrir(long associado, LocalDate vencimento, LocalDate hoje, Instant agora) {
        List<MarcaNegativacao> marcas = associados.marcas(associado);
        long dias = ChronoUnit.DAYS.between(vencimento, hoje);
        Coluna coluna = Regua.entrada(marcas, dias);
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        try {
            jdbc.sql("insert into inad_caso (associado_id, coluna, situacao, vencimento_referencia, coluna_desde,"
                            + " aberto_em) values (:a, :c, 'ABERTO', :d, :agora, :agora)")
                    .param("a", associado)
                    .param("c", coluna.name())
                    .param("d", vencimento)
                    .param("agora", Timestamp.from(agora))
                    .update(chave);
        } catch (DuplicateKeyException e) {
            return false; // outra sincronização abriu ao mesmo tempo
        }
        long caso = chave.getKey().longValue();
        String detalhe = marcas.isEmpty()
                ? "Cobrança vencida desde " + DATA.format(vencimento) + " (D+" + dias + ")"
                : "Marca de negativação: "
                        + String.join(
                                ", ",
                                marcas.stream().map(MarcaNegativacao::rotulo).toList());
        evento(
                caso,
                TipoEvento.ENTRADA,
                null,
                coluna,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                detalhe,
                null,
                agora);
        return true;
    }

    private void regularizar(long caso, long associado, LocalDate hoje, Instant agora) {
        jdbc.sql("update inad_caso set situacao = 'REGULARIZADO', encerrado_em = :agora, versao = versao + 1"
                        + " where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("id", caso)
                .update();
        concluirLembretes(caso, null, agora);
        evento(
                caso,
                TipoEvento.REGULARIZADO,
                null,
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "Sem cobrança vencida: caso regularizado.",
                null,
                agora);
        if (protestadoOuNegativado(associado)) {
            LocalDate prazo = calendario.somarDiasUteis(hoje, PRAZO_RETIRADA_DIAS_UTEIS);
            long pendencia = associados.retirarProtestoNegativacao(
                    associado,
                    caso,
                    "Retirar protesto/negativação até " + DATA.format(prazo) + " (" + PRAZO_RETIRADA_DIAS_UTEIS
                            + " dias úteis depois do pagamento): o caso de inadimplência foi regularizado.");
            guardarPrazoRetirada(caso, prazo, pendencia);
        }
    }

    /** Prazo e pendência da retirada, para os avisos no sino (1 dia útil antes e vencida). */
    private void guardarPrazoRetirada(long caso, LocalDate prazo, long pendencia) {
        jdbc.sql("update inad_caso set retirada_prazo = :prazo, retirada_pendencia_id = :p where id = :id")
                .param("prazo", prazo)
                .param("p", pendencia > 0 ? pendencia : null)
                .param("id", caso)
                .update();
    }

    private boolean protestadoOuNegativado(long associado) {
        List<MarcaNegativacao> marcas = associados.marcas(associado);
        return marcas.contains(MarcaNegativacao.PROTESTO) || marcas.contains(MarcaNegativacao.SCPC);
    }

    // ------------------------------------------------------------------ cobranças vencidas

    private static final String VENCIDAS = "select v.* from ("
            + " select c.associado_id, 'EM_CONTA' origem, c.id, c.codigo referencia, c.competencia, c.vencimento,"
            + "  greatest(c.valor - case when c.situacao = 'PARCIAL' then coalesce(c.valor_pago, 0) else 0 end, 0)"
            + "  valor from cobranca c where c.situacao in ('AGUARDANDO', 'VENCIDA', 'PARCIAL')"
            + "  and c.vencimento < :hoje"
            + " union all"
            + " select g.associado_id, 'GDASH', g.id, g.gdash_id, g.competencia, g.vencimento,"
            + "  coalesce(g.valor_total, 0) from cobranca_gdash g"
            + "  where g.situacao in ('VENCIDA', 'AGUARDANDO_PAGAMENTO') and g.vencimento < :hoje"
            + ") v";

    /** Cobranças vencidas (Em Conta e GDASH) de um associado, ou de todos com {@code associado} nulo. */
    private List<CobrancaVencidaDe> vencidas(Long associado, LocalDate hoje) {
        return jdbc.sql(VENCIDAS + (associado == null ? "" : " where v.associado_id = :a")
                        + " order by v.vencimento, v.origem, v.id")
                .param("hoje", hoje)
                .params(associado == null ? Map.of() : Map.of("a", associado))
                .query((rs, n) -> new CobrancaVencidaDe(
                        rs.getLong("associado_id"),
                        Origem.valueOf(rs.getString("origem")),
                        rs.getLong("id"),
                        rs.getString("referencia"),
                        rs.getString("competencia"),
                        rs.getDate("vencimento").toLocalDate(),
                        rs.getBigDecimal("valor"),
                        ChronoUnit.DAYS.between(rs.getDate("vencimento").toLocalDate(), hoje)))
                .list();
    }

    /** Cobrança vencida com o associado, para agrupar. */
    private record CobrancaVencidaDe(
            long associadoId,
            Origem origem,
            long id,
            String referencia,
            String competencia,
            LocalDate vencimento,
            BigDecimal valor,
            long dias) {
        CobrancaVencida cobranca() {
            return new CobrancaVencida(origem, id, referencia, competencia, vencimento, valor, dias);
        }
    }

    // ------------------------------------------------------------------ quadro

    @Transactional(readOnly = true)
    public Quadro quadro(Filtro filtro) {
        LocalDate hoje = hoje();
        boolean util = calendario.diaUtil(hoje);
        Filtro f = filtro == null ? Filtro.vazio() : filtro;
        String termo = f.busca() == null ? "" : f.busca().strip().toLowerCase(java.util.Locale.ROOT);
        List<Cartao> cartoes = cartoes(null, hoje, util).stream()
                .filter(c -> termo.isEmpty()
                        || c.associadoNome().toLowerCase(java.util.Locale.ROOT).contains(termo)
                        || c.ucs().stream().anyMatch(uc -> uc.contains(termo)))
                .filter(c -> f.instituicaoId() == null || f.instituicaoId().equals(c.instituicaoId()))
                .filter(c -> f.usinaId() == null || c.usinas().stream().anyMatch(u -> u.id() == f.usinaId()))
                .filter(c -> f.semResponsavel()
                        ? c.responsavelId() == null
                        : f.responsavelId() == null || f.responsavelId().equals(c.responsavelId()))
                .filter(c -> f.diasMinimo() == null || c.dias() >= f.diasMinimo())
                .filter(c -> f.diasMaximo() == null || c.dias() <= f.diasMaximo())
                .filter(c -> f.valorMinimo() == null || c.totalVencido().compareTo(f.valorMinimo()) >= 0)
                .filter(c -> f.valorMaximo() == null || c.totalVencido().compareTo(f.valorMaximo()) <= 0)
                .filter(c -> !f.contatarHoje() || c.contatarHoje())
                .filter(c -> !f.promessaVencida() || c.promessaVencida())
                .filter(c -> !f.atrasadosNaRegua() || c.atrasadoNaRegua())
                .filter(c -> !f.acordoEmAtraso() || c.acordoEmAtraso())
                .filter(c -> f.origem() == null || c.temOrigem(f.origem()))
                .sorted(Comparator.comparing(Cartao::dias).reversed().thenComparing(Cartao::id))
                .toList();
        Map<Coluna, long[]> quantidades = new EnumMap<>(Coluna.class);
        Map<Coluna, BigDecimal> valores = new EnumMap<>(Coluna.class);
        for (Coluna c : Coluna.values()) {
            quantidades.put(c, new long[1]);
            valores.put(c, BigDecimal.ZERO);
        }
        for (Cartao c : cartoes) {
            quantidades.get(c.coluna())[0]++;
            valores.merge(c.coluna(), c.totalVencido(), BigDecimal::add);
        }
        List<TotalColuna> totais = new ArrayList<>();
        for (Coluna c : Coluna.values()) {
            totais.add(new TotalColuna(c, quantidades.get(c)[0], valores.get(c)));
        }
        return new Quadro(hoje, util, cartoes, totais);
    }

    @Transactional(readOnly = true)
    public Detalhe detalhe(long casoId) {
        LocalDate hoje = hoje();
        List<Cartao> encontrados = cartoes(casoId, hoje, calendario.diaUtil(hoje));
        if (encontrados.isEmpty()) {
            throw casoNaoEncontrado();
        }
        Cartao cartao = encontrados.getFirst();
        List<CobrancaVencida> cobrancas = cartao.situacao() == Situacao.ABERTO
                ? vencidas(cartao.associadoId(), hoje).stream()
                        .map(CobrancaVencidaDe::cobranca)
                        .toList()
                : List.of();
        List<Evento> eventos = jdbc.sql("select * from inad_evento where caso_id = :id order by ocorrido_em, id")
                .param("id", casoId)
                .query(Inadimplencia::evento)
                .list();
        List<Parcela> parcelas = jdbc.sql("select id, numero, vencimento, valor, paga_em from inad_parcela"
                        + " where caso_id = :id order by acordo_evento_id, numero")
                .param("id", casoId)
                .query((rs, n) -> new Parcela(
                        rs.getLong("id"),
                        rs.getInt("numero"),
                        rs.getDate("vencimento").toLocalDate(),
                        rs.getBigDecimal("valor"),
                        data(rs, "paga_em")))
                .list();
        List<Lembrete> lembretes = jdbc.sql("select id, tipo, data, valor, parcela_id from inad_lembrete"
                        + " where caso_id = :id and concluido_em is null order by data, id")
                .param("id", casoId)
                .query((rs, n) -> new Lembrete(
                        rs.getLong("id"),
                        TipoLembrete.valueOf(rs.getString("tipo")),
                        rs.getDate("data").toLocalDate(),
                        rs.getBigDecimal("valor"),
                        rs.getObject("parcela_id", Long.class)))
                .list();
        return new Detalhe(cartao, cobrancas, eventos, parcelas, lembretes);
    }

    /** Cartões dos casos abertos ({@code casoId} nulo) ou de um caso (aberto ou não). */
    private List<Cartao> cartoes(Long casoId, LocalDate hoje, boolean diaUtil) {
        String casos = casoId == null ? "c.situacao = 'ABERTO'" : "c.id = :caso";
        String doQuadro = casoId == null
                ? "(select associado_id from inad_caso where situacao = 'ABERTO')"
                : "(select associado_id from inad_caso where id = :caso)";
        Map<String, Object> params = casoId == null ? Map.of() : Map.of("caso", casoId);

        Map<Long, List<CobrancaVencidaDe>> vencidasPorAssociado = new HashMap<>();
        jdbc.sql(VENCIDAS + " where v.associado_id in " + doQuadro)
                .param("hoje", hoje)
                .params(params)
                .query((rs, n) -> vencidasPorAssociado
                        .computeIfAbsent(rs.getLong("associado_id"), k -> new ArrayList<>())
                        .add(new CobrancaVencidaDe(
                                rs.getLong("associado_id"),
                                Origem.valueOf(rs.getString("origem")),
                                rs.getLong("id"),
                                rs.getString("referencia"),
                                rs.getString("competencia"),
                                rs.getDate("vencimento").toLocalDate(),
                                rs.getBigDecimal("valor"),
                                0)))
                .list();
        Map<Long, List<String>> ucs = new HashMap<>();
        jdbc.sql("select associado_id, numero from unidade_consumidora where associado_id in " + doQuadro
                        + " order by numero")
                .params(params)
                .query((rs, n) -> ucs.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                        .add(rs.getString(2)))
                .list();
        Map<Long, List<Usina>> usinas = new HashMap<>();
        jdbc.sql("select distinct v.associado_id, u.id, u.nome from vinculo_uc_usina v join usina u"
                        + " on u.id = v.usina_id where v.fim is null and v.associado_id in " + doQuadro
                        + " order by u.nome")
                .params(params)
                .query((rs, n) -> usinas.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                        .add(new Usina(rs.getLong(2), rs.getString(3))))
                .list();
        String dosCasos = casoId == null ? "(select id from inad_caso where situacao = 'ABERTO')" : "(:caso)";
        Map<Long, Object[]> ultimoContato = new HashMap<>();
        jdbc.sql("select e.caso_id, e.ocorrido_em, e.canal from inad_evento e where e.tipo = 'CONTATO'"
                        + " and e.caso_id in " + dosCasos + " order by e.ocorrido_em, e.id")
                .params(params)
                .query((rs, n) -> ultimoContato.put(
                        rs.getLong(1), new Object[] {rs.getTimestamp(2).toInstant(), rs.getString(3)}))
                .list();
        Map<Long, List<Lembrete>> lembretes = new HashMap<>();
        jdbc.sql("select caso_id, id, tipo, data, valor, parcela_id from inad_lembrete where concluido_em is null"
                        + " and caso_id in " + dosCasos + " order by data, id")
                .params(params)
                .query((rs, n) -> lembretes
                        .computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                        .add(new Lembrete(
                                rs.getLong(2),
                                TipoLembrete.valueOf(rs.getString(3)),
                                rs.getDate(4).toLocalDate(),
                                rs.getBigDecimal(5),
                                rs.getObject(6, Long.class))))
                .list();

        return jdbc.sql("select c.*, a.nome associado_nome, a.instituicao_id, i.nome instituicao_nome, a.negativacao"
                        + " from inad_caso c join associado a on a.id = c.associado_id"
                        + " left join instituicao i on i.id = a.instituicao_id where " + casos)
                .params(params)
                .query((rs, n) -> {
                    long id = rs.getLong("id");
                    long associado = rs.getLong("associado_id");
                    List<CobrancaVencidaDe> vencidas = vencidasPorAssociado.getOrDefault(associado, List.of());
                    BigDecimal emConta = BigDecimal.ZERO;
                    BigDecimal gdash = BigDecimal.ZERO;
                    for (CobrancaVencidaDe v : vencidas) {
                        if (v.origem() == Origem.EM_CONTA) {
                            emConta = emConta.add(v.valor());
                        } else {
                            gdash = gdash.add(v.valor());
                        }
                    }
                    LocalDate referencia = rs.getDate("vencimento_referencia").toLocalDate();
                    long dias = ChronoUnit.DAYS.between(referencia, hoje);
                    Coluna coluna = Coluna.valueOf(rs.getString("coluna"));
                    Situacao situacao = Situacao.valueOf(rs.getString("situacao"));
                    Object[] contato = ultimoContato.get(id);
                    Instant contatoEm = contato == null ? null : (Instant) contato[0];
                    Canal canal = contato == null || contato[1] == null ? null : Canal.valueOf((String) contato[1]);
                    List<Lembrete> pendentes = lembretes.getOrDefault(id, List.of());
                    Lembrete proximo = pendentes.isEmpty() ? null : pendentes.getFirst();
                    boolean promessa = pendentes.stream().anyMatch(l -> l.tipo() == TipoLembrete.PROMESSA);
                    boolean promessaVencida = pendentes.stream()
                            .anyMatch(l -> l.tipo() == TipoLembrete.PROMESSA
                                    && l.data().isBefore(hoje));
                    boolean acordoEmAtraso = coluna == Coluna.EM_ACORDO
                            && pendentes.stream()
                                    .anyMatch(l -> l.tipo() == TipoLembrete.PARCELA
                                            && l.data().isBefore(hoje));
                    boolean contatadoHoje = contatoEm != null
                            && contatoEm.atZone(FUSO).toLocalDate().equals(hoje);
                    boolean aberto = situacao == Situacao.ABERTO;
                    return new Cartao(
                            id,
                            associado,
                            rs.getString("associado_nome"),
                            ucs.getOrDefault(associado, List.of()),
                            rs.getObject("instituicao_id", Long.class),
                            rs.getString("instituicao_nome"),
                            usinas.getOrDefault(associado, List.of()),
                            situacao,
                            coluna,
                            rs.getTimestamp("coluna_desde").toInstant(),
                            rs.getTimestamp("aberto_em").toInstant(),
                            Regua.sugerida(dias),
                            aberto && Regua.atrasado(coluna, dias),
                            referencia,
                            dias,
                            emConta.add(gdash),
                            emConta,
                            gdash,
                            vencidas.size(),
                            rs.getObject("responsavel_id", Long.class),
                            contatoEm,
                            canal,
                            proximo == null ? null : proximo.data(),
                            proximo == null ? null : proximo.tipo(),
                            aberto && diaUtil && coluna.cobrancaDiaria() && !contatadoHoje,
                            promessa,
                            promessaVencida,
                            aberto && acordoEmAtraso,
                            marcas(rs.getString("negativacao")),
                            rs.getLong("versao"));
                })
                .list();
    }

    private static List<MarcaNegativacao> marcas(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(texto.split(","))
                .map(MarcaNegativacao::valueOf)
                .sorted()
                .toList();
    }

    // ------------------------------------------------------------------ movimento

    private record Caso(long id, long associadoId, Coluna coluna, Situacao situacao, Long responsavelId, long versao) {}

    private Caso travar(long casoId) {
        return jdbc.sql("select id, associado_id, coluna, situacao, responsavel_id, versao from inad_caso"
                        + " where id = :id for update")
                .param("id", casoId)
                .query((rs, n) -> new Caso(
                        rs.getLong(1),
                        rs.getLong(2),
                        Coluna.valueOf(rs.getString(3)),
                        Situacao.valueOf(rs.getString(4)),
                        rs.getObject(5, Long.class),
                        rs.getLong(6)))
                .optional()
                .orElseThrow(Inadimplencia::casoNaoEncontrado);
    }

    private Caso travarAberto(long casoId, Long versao) {
        Caso caso = travar(casoId);
        if (versao != null && caso.versao() != versao) {
            throw FalhaFaturas.conflito(
                    "CONFLITO_CONCORRENTE",
                    "O caso foi alterado por outra pessoa. Recarregue e confira de novo.",
                    null);
        }
        if (caso.situacao() != Situacao.ABERTO) {
            throw FalhaFaturas.conflito("CASO_REGULARIZADO", "Este caso já foi regularizado.", null);
        }
        return caso;
    }

    /**
     * Move o caso para outra coluna. Para trás: justificativa obrigatória (relatório de revisão). Para a frente numa
     * coluna de ação: a ação é obrigatória e registrada junto (Negativado também exclui da usina; Em acordo pede as
     * parcelas). Prescrito: confirmação obrigatória; com protesto ou negativação, abre a pendência de retirada.
     */
    @Transactional
    public void mover(long autor, long casoId, long versao, Movimento m) {
        Caso caso = travarAberto(casoId, versao);
        Coluna destino = m.destino();
        if (destino == null) {
            throw campo("destino", "Escolha a coluna de destino.");
        }
        if (destino == caso.coluna()) {
            throw campo("destino", "O caso já está nesta coluna.");
        }
        boolean retrocesso = destino.ordem() < caso.coluna().ordem();
        String justificativa = null;
        if (retrocesso) {
            justificativa = texto(m.justificativa());
            if (justificativa == null || justificativa.length() < MINIMO_JUSTIFICATIVA) {
                throw campo(
                        "justificativa",
                        "Voltar uma coluna exige justificativa (de " + MINIMO_JUSTIFICATIVA + " a " + MAXIMO_TEXTO
                                + " caracteres).");
            }
            if (justificativa.length() > MAXIMO_TEXTO) {
                throw campo("justificativa", "Use no máximo " + MAXIMO_TEXTO + " caracteres.");
            }
        }
        LocalDate hoje = hoje();
        Instant agora = clock.instant();
        AcaoInformada acao = m.acao();
        if (destino == Coluna.PRESCRITO && !m.confirmarPrescricao()) {
            throw campo(
                    "confirmarPrescricao",
                    "Confirme a mudança para Prescrito (5 anos desde o vencimento mais antigo).");
        }
        boolean exigeAcao = destino.acao() && !retrocesso;
        if (exigeAcao) {
            if (acao == null || acao.data() == null) {
                throw campo("acao", "Registre a ação de \"" + destino.rotulo() + "\" (data obrigatória).");
            }
            validarAcao(acao, hoje);
        }
        List<ParcelaInformada> parcelas = List.of();
        if (destino == Coluna.EM_ACORDO && !retrocesso) {
            parcelas = validarParcelas(m.parcelas());
        }

        jdbc.sql("update inad_caso set coluna = :c, coluna_desde = :agora, versao = versao + 1 where id = :id")
                .param("c", destino.name())
                .param("agora", Timestamp.from(agora))
                .param("id", casoId)
                .update();
        evento(
                casoId,
                TipoEvento.MOVIMENTO,
                caso.coluna(),
                destino,
                retrocesso,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                justificativa,
                autor,
                agora);
        if (caso.coluna() == Coluna.EM_ACORDO) {
            // Voltou para a régua: as parcelas pendentes deixam de ser lembradas (o acordo foi desfeito).
            concluirLembretes(casoId, TipoLembrete.PARCELA, agora);
        }

        if (exigeAcao) {
            switch (destino) {
                case PROTESTADO -> registrarAcaoSemConferir(autor, caso, TipoAcao.PROTESTO, acao, agora);
                case NEGATIVADO -> {
                    registrarAcaoSemConferir(autor, caso, TipoAcao.NEGATIVACAO_SCPC, acao, agora);
                    registrarAcaoSemConferir(
                            autor,
                            caso,
                            TipoAcao.EXCLUSAO_USINA,
                            new AcaoInformada(acao.data(), null, null, "Exclusão da usina por inadimplência"),
                            agora);
                }
                case COBRANCA_JUDICIAL -> registrarAcaoSemConferir(autor, caso, TipoAcao.AJUIZAMENTO, acao, agora);
                case EM_ACORDO -> registrarAcordo(autor, caso, acao, parcelas, agora);
                default -> throw new IllegalStateException(destino.name());
            }
        }
        if (destino == Coluna.PRESCRITO) {
            evento(
                    casoId,
                    TipoEvento.ACAO,
                    null,
                    null,
                    false,
                    null,
                    null,
                    null,
                    TipoAcao.PRESCRICAO,
                    hoje,
                    null,
                    null,
                    "Prescrição confirmada (5 anos)",
                    autor,
                    agora);
            if (protestadoOuNegativado(caso.associadoId())) {
                // Mesmo prazo da regularização (5 dias úteis), com os mesmos avisos no sino (14/12/2026).
                LocalDate prazo = calendario.somarDiasUteis(hoje, PRAZO_RETIRADA_DIAS_UTEIS);
                long pendencia = associados.retirarProtestoNegativacao(
                        caso.associadoId(),
                        casoId,
                        "Retirar protesto/negativação até " + DATA.format(prazo) + " (" + PRAZO_RETIRADA_DIAS_UTEIS
                                + " dias úteis): o caso prescreveu (a negativação não pode passar de 5 anos).");
                guardarPrazoRetirada(casoId, prazo, pendencia);
            }
        }
    }

    private void registrarAcordo(
            long autor, Caso caso, AcaoInformada acao, List<ParcelaInformada> parcelas, Instant agora) {
        BigDecimal total = parcelas.stream().map(ParcelaInformada::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        String detalhe = parcelas.size()
                + (parcelas.size() == 1 ? " parcela" : " parcelas")
                + (acao.observacao() == null ? "" : " · " + texto(acao.observacao()));
        long eventoAcordo = evento(
                caso.id(),
                TipoEvento.ACAO,
                null,
                null,
                false,
                null,
                null,
                null,
                TipoAcao.ACORDO,
                acao.data(),
                texto(acao.protocolo()),
                total,
                limitar(detalhe),
                autor,
                agora);
        int numero = 0;
        for (ParcelaInformada p : parcelas) {
            numero++;
            GeneratedKeyHolder chave = new GeneratedKeyHolder();
            jdbc.sql("insert into inad_parcela (caso_id, acordo_evento_id, numero, vencimento, valor)"
                            + " values (:caso, :evento, :numero, :vencimento, :valor)")
                    .param("caso", caso.id())
                    .param("evento", eventoAcordo)
                    .param("numero", numero)
                    .param("vencimento", p.vencimento())
                    .param("valor", p.valor())
                    .update(chave);
            jdbc.sql("insert into inad_lembrete (caso_id, tipo, data, valor, parcela_id, evento_id)"
                            + " values (:caso, 'PARCELA', :data, :valor, :parcela, :evento)")
                    .param("caso", caso.id())
                    .param("data", p.vencimento())
                    .param("valor", p.valor())
                    .param("parcela", chave.getKey().longValue())
                    .param("evento", eventoAcordo)
                    .update();
        }
    }

    private List<ParcelaInformada> validarParcelas(List<ParcelaInformada> parcelas) {
        if (parcelas == null || parcelas.isEmpty()) {
            throw campo("parcelas", "Informe as parcelas do acordo (data e valor de cada uma).");
        }
        if (parcelas.size() > MAXIMO_PARCELAS) {
            throw campo("parcelas", "Use no máximo " + MAXIMO_PARCELAS + " parcelas.");
        }
        for (ParcelaInformada p : parcelas) {
            if (p == null || p.vencimento() == null || p.valor() == null) {
                throw campo("parcelas", "Cada parcela precisa de data e valor.");
            }
            if (p.valor().signum() <= 0 || p.valor().scale() > 2) {
                throw campo("parcelas", "O valor de cada parcela é positivo, com até duas casas decimais.");
            }
        }
        return parcelas.stream()
                .sorted(Comparator.comparing(ParcelaInformada::vencimento))
                .toList();
    }

    private void validarAcao(AcaoInformada acao, LocalDate hoje) {
        if (acao.data().isAfter(hoje)) {
            throw campo("acao", "A data da ação não pode ser futura.");
        }
        if (acao.custo() != null && (acao.custo().signum() < 0 || acao.custo().scale() > 2)) {
            throw campo("custo", "Informe o custo com até duas casas decimais.");
        }
        if (acao.protocolo() != null && acao.protocolo().strip().length() > 60) {
            throw campo("protocolo", "Use no máximo 60 caracteres no protocolo.");
        }
        if (acao.observacao() != null && acao.observacao().strip().length() > MAXIMO_TEXTO) {
            throw campo("observacao", "Use no máximo " + MAXIMO_TEXTO + " caracteres.");
        }
    }

    // ------------------------------------------------------------------ ações avulsas

    /**
     * Ação registrada sem mover o caso (ex.: retirada do protesto, rescisão do contrato). Acordo e prescrição só pelo
     * movimento. As retiradas valem também no caso regularizado (a pendência de retirada abre depois do pagamento).
     */
    @Transactional
    public void registrarAcao(long autor, long casoId, TipoAcao tipo, AcaoInformada acao) {
        if (tipo == null) {
            throw campo("tipo", "Escolha o tipo da ação.");
        }
        if (tipo == TipoAcao.ACORDO || tipo == TipoAcao.PRESCRICAO) {
            throw campo("tipo", "Acordo e prescrição são registrados ao mover o caso para a coluna.");
        }
        if (acao == null || acao.data() == null) {
            throw campo("data", "Informe a data da ação.");
        }
        boolean retirada = tipo == TipoAcao.RETIRADA_PROTESTO || tipo == TipoAcao.RETIRADA_NEGATIVACAO;
        Caso caso = retirada ? travar(casoId) : travarAberto(casoId, null);
        validarAcao(acao, hoje());
        registrarAcaoSemConferir(autor, caso, tipo, acao, clock.instant());
    }

    private void registrarAcaoSemConferir(long autor, Caso caso, TipoAcao tipo, AcaoInformada acao, Instant agora) {
        evento(
                caso.id(),
                TipoEvento.ACAO,
                null,
                null,
                false,
                null,
                null,
                null,
                tipo,
                acao.data(),
                texto(acao.protocolo()),
                acao.custo(),
                limitar(texto(acao.observacao())),
                autor,
                agora);
        String detalhe = "Inadimplência · caso " + caso.id();
        switch (tipo) {
            case PROTESTO ->
                associados.ajustarMarcas(
                        autor,
                        caso.associadoId(),
                        EnumSet.of(MarcaNegativacao.PROTESTO),
                        Set.of(),
                        acao.data(),
                        detalhe);
            case NEGATIVACAO_SCPC ->
                associados.ajustarMarcas(
                        autor, caso.associadoId(), EnumSet.of(MarcaNegativacao.SCPC), Set.of(), acao.data(), detalhe);
            case AJUIZAMENTO ->
                associados.ajustarMarcas(
                        autor,
                        caso.associadoId(),
                        EnumSet.of(MarcaNegativacao.COBRANCA_JUDICIAL),
                        Set.of(),
                        acao.data(),
                        detalhe);
            case RETIRADA_PROTESTO -> retirar(autor, caso, MarcaNegativacao.PROTESTO, acao.data(), detalhe);
            case RETIRADA_NEGATIVACAO -> retirar(autor, caso, MarcaNegativacao.SCPC, acao.data(), detalhe);
            case EXCLUSAO_USINA -> associados.excluirDaUsina(autor, caso.associadoId(), detalhe);
            default -> {
                // Rescisão do contrato e "outro": só o registro no histórico do caso.
            }
        }
    }

    private void retirar(long autor, Caso caso, MarcaNegativacao marca, LocalDate data, String detalhe) {
        associados.ajustarMarcas(autor, caso.associadoId(), Set.of(), EnumSet.of(marca), data, detalhe);
        if (!protestadoOuNegativado(caso.associadoId())) {
            associados.retiradaConcluida(caso.associadoId());
        }
    }

    // ------------------------------------------------------------------ contato, parcela e responsável

    /**
     * Contato registrado (os avisos são registrados, não enviados). Promessa de pagamento: lembrete na data
     * prometida (substitui a promessa pendente anterior). "Pagou": encerra as promessas pendentes.
     */
    @Transactional
    public void registrarContato(long autor, long casoId, Contato c) {
        Caso caso = travarAberto(casoId, null);
        Instant agora = clock.instant();
        Instant quando = c.ocorridoEm() == null ? agora : c.ocorridoEm();
        if (quando.isAfter(agora.plusSeconds(60))) {
            throw campo("ocorridoEm", "A data do contato não pode ser futura.");
        }
        Instant abertoEm = jdbc.sql("select aberto_em from inad_caso where id = :id")
                .param("id", casoId)
                .query((rs, n) -> rs.getTimestamp(1).toInstant())
                .single();
        if (quando.isBefore(abertoEm.truncatedTo(ChronoUnit.MINUTES))) {
            throw campo("ocorridoEm", "A data do contato não pode ser anterior à abertura do caso.");
        }
        if (c.canal() == null) {
            throw campo("canal", "Escolha o canal.");
        }
        if (c.tipo() == null) {
            throw campo("tipo", "Escolha o tipo do contato.");
        }
        if (c.resultado() == null) {
            throw campo("resultado", "Escolha o resultado.");
        }
        String observacao = texto(c.observacao());
        if (observacao != null && observacao.length() > MAXIMO_TEXTO) {
            throw campo("observacao", "Use no máximo " + MAXIMO_TEXTO + " caracteres.");
        }
        boolean promessa = c.resultado() == Resultado.PROMESSA_PAGAMENTO;
        if (promessa) {
            if (c.promessaData() == null) {
                throw campo("promessaData", "Informe a data prometida para o pagamento.");
            }
            if (c.promessaData().isBefore(quando.atZone(FUSO).toLocalDate())) {
                throw campo("promessaData", "A data prometida não pode ser anterior ao contato.");
            }
            if (c.promessaValor() != null
                    && (c.promessaValor().signum() <= 0 || c.promessaValor().scale() > 2)) {
                throw campo("promessaValor", "Informe o valor prometido com até duas casas decimais.");
            }
        }
        long evento = evento(
                casoId,
                TipoEvento.CONTATO,
                null,
                null,
                false,
                c.canal(),
                c.tipo(),
                c.resultado(),
                null,
                promessa ? c.promessaData() : null,
                null,
                promessa ? c.promessaValor() : null,
                observacao,
                autor,
                quando);
        if (promessa || c.resultado() == Resultado.PAGOU) {
            concluirLembretes(caso.id(), TipoLembrete.PROMESSA, agora);
        }
        if (promessa) {
            jdbc.sql("insert into inad_lembrete (caso_id, tipo, data, valor, evento_id)"
                            + " values (:caso, 'PROMESSA', :data, :valor, :evento)")
                    .param("caso", caso.id())
                    .param("data", c.promessaData())
                    .param("valor", c.promessaValor())
                    .param("evento", evento)
                    .update();
        }
    }

    /** Registro "pagou" de uma parcela do acordo: encerra o lembrete dela (e o selo "acordo em atraso"). */
    @Transactional
    public void registrarPagamentoParcela(long autor, long casoId, long parcelaId, LocalDate data) {
        Caso caso = travarAberto(casoId, null);
        LocalDate hoje = hoje();
        LocalDate paga = data == null ? hoje : data;
        if (paga.isAfter(hoje)) {
            throw campo("data", "A data do pagamento não pode ser futura.");
        }
        Map<String, Object> parcela = jdbc
                .sql("select numero, valor, paga_em from inad_parcela where id = :p" + " and caso_id = :c for update")
                .param("p", parcelaId)
                .param("c", caso.id())
                .query()
                .listOfRows()
                .stream()
                .findFirst()
                .orElseThrow(() -> FalhaFaturas.naoEncontrado("PARCELA_NAO_ENCONTRADA", "Parcela não encontrada."));
        if (parcela.get("paga_em") != null) {
            throw FalhaFaturas.conflito("PARCELA_JA_PAGA", "O pagamento desta parcela já foi registrado.", null);
        }
        Instant agora = clock.instant();
        jdbc.sql("update inad_parcela set paga_em = :d, paga_registrada_por = :autor where id = :p")
                .param("d", paga)
                .param("autor", autor)
                .param("p", parcelaId)
                .update();
        jdbc.sql("update inad_lembrete set concluido_em = :agora where parcela_id = :p and concluido_em is null")
                .param("agora", Timestamp.from(agora))
                .param("p", parcelaId)
                .update();
        evento(
                caso.id(),
                TipoEvento.PARCELA_PAGA,
                null,
                null,
                false,
                null,
                null,
                null,
                null,
                paga,
                null,
                (BigDecimal) parcela.get("valor"),
                "Parcela " + parcela.get("numero") + " paga",
                autor,
                agora);
    }

    /** Atribui (ou tira, com nulo) a pessoa responsável pelo caso. */
    @Transactional
    public void atribuir(long autor, long casoId, long versao, Long responsavel) {
        Caso caso = travarAberto(casoId, versao);
        if (responsavel != null && !autoria.ativos(List.of(responsavel)).contains(responsavel)) {
            throw campo("responsavelId", "Escolha um usuário ativo da equipe.");
        }
        if (Objects.equals(caso.responsavelId(), responsavel)) {
            return;
        }
        Instant agora = clock.instant();
        jdbc.sql("update inad_caso set responsavel_id = :r, versao = versao + 1 where id = :id")
                .param("r", responsavel)
                .param("id", casoId)
                .update();
        String nome = responsavel == null
                ? "ninguém"
                : autoria.nomes(List.of(responsavel)).getOrDefault(responsavel, "—");
        evento(
                casoId,
                TipoEvento.RESPONSAVEL,
                null,
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "Atribuído a " + nome,
                autor,
                agora);
    }

    // ------------------------------------------------------------------ apoio

    private void concluirLembretes(long caso, TipoLembrete tipo, Instant agora) {
        jdbc.sql("update inad_lembrete set concluido_em = :agora where caso_id = :caso and concluido_em is null"
                        + (tipo == null ? "" : " and tipo = :tipo"))
                .param("agora", Timestamp.from(agora))
                .param("caso", caso)
                .params(tipo == null ? Map.of() : Map.of("tipo", tipo.name()))
                .update();
    }

    @SuppressWarnings("java:S107")
    private long evento(
            long caso,
            TipoEvento tipo,
            Coluna de,
            Coluna para,
            boolean retrocesso,
            Canal canal,
            TipoContato tipoContato,
            Resultado resultado,
            TipoAcao acao,
            LocalDate data,
            String protocolo,
            BigDecimal valor,
            String detalhe,
            Long autor,
            Instant quando) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("caso", caso);
        p.put("tipo", tipo.name());
        p.put("de", de == null ? null : de.name());
        p.put("para", para == null ? null : para.name());
        p.put("retrocesso", retrocesso);
        p.put("canal", canal == null ? null : canal.name());
        p.put("tipoContato", tipoContato == null ? null : tipoContato.name());
        p.put("resultado", resultado == null ? null : resultado.name());
        p.put("acao", acao == null ? null : acao.name());
        p.put("data", data);
        p.put("protocolo", protocolo);
        p.put("valor", valor);
        p.put("detalhe", limitar(detalhe));
        p.put("autor", autor);
        p.put("quando", Timestamp.from(quando));
        p.put("registrado", Timestamp.from(clock.instant()));
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        jdbc.sql("insert into inad_evento (caso_id, tipo, coluna_de, coluna_para, retrocesso, canal, tipo_contato,"
                        + " resultado, acao, data_referencia, protocolo, valor, detalhe, autor_usuario_id, ocorrido_em,"
                        + " registrado_em) values (:caso, :tipo, :de, :para, :retrocesso, :canal, :tipoContato,"
                        + " :resultado, :acao, :data, :protocolo, :valor, :detalhe, :autor, :quando, :registrado)")
                .params(p)
                .update(chave);
        return chave.getKey().longValue();
    }

    private static Evento evento(ResultSet rs, int n) throws SQLException {
        return new Evento(
                rs.getLong("id"),
                TipoEvento.valueOf(rs.getString("tipo")),
                enumOuNulo(Coluna.class, rs.getString("coluna_de")),
                enumOuNulo(Coluna.class, rs.getString("coluna_para")),
                rs.getBoolean("retrocesso"),
                enumOuNulo(Canal.class, rs.getString("canal")),
                enumOuNulo(TipoContato.class, rs.getString("tipo_contato")),
                enumOuNulo(Resultado.class, rs.getString("resultado")),
                enumOuNulo(TipoAcao.class, rs.getString("acao")),
                data(rs, "data_referencia"),
                rs.getString("protocolo"),
                rs.getBigDecimal("valor"),
                rs.getString("detalhe"),
                rs.getObject("autor_usuario_id", Long.class),
                rs.getTimestamp("ocorrido_em").toInstant(),
                rs.getTimestamp("registrado_em").toInstant());
    }

    private static <E extends Enum<E>> E enumOuNulo(Class<E> tipo, String valor) {
        return valor == null ? null : Enum.valueOf(tipo, valor);
    }

    private static LocalDate data(ResultSet rs, String coluna) throws SQLException {
        java.sql.Date d = rs.getDate(coluna);
        return d == null ? null : d.toLocalDate();
    }

    private static String texto(String valor) {
        if (valor == null) {
            return null;
        }
        String limpo = valor.strip();
        return limpo.isEmpty() ? null : limpo;
    }

    private static String limitar(String texto) {
        return texto == null || texto.length() <= MAXIMO_TEXTO ? texto : texto.substring(0, MAXIMO_TEXTO - 1) + "…";
    }

    private static FalhaFaturas campo(String campo, String mensagem) {
        return FalhaFaturas.camposInvalidos(Map.of(campo, mensagem));
    }

    static FalhaFaturas casoNaoEncontrado() {
        return FalhaFaturas.naoEncontrado("CASO_NAO_ENCONTRADO", "Caso de inadimplência não encontrado.");
    }
}

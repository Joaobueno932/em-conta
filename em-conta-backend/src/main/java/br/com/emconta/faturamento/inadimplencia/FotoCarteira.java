package br.com.emconta.faturamento.inadimplencia;

import br.com.emconta.configuracoes.CalendarioDiasUteis;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Foto diária da carteira de inadimplência (indicadores, etapa 6): por coluna, investidor e origem, a quantidade de
 * casos abertos e o valor vencido; e os casos que estavam para "contatar hoje" (colunas 1 a 6, dia útil). Uma foto
 * por dia: o job confere de hora em hora e tira a do dia se ainda não existe (assim um dia com o sistema parado logo
 * cedo não se perde). A série começa no primeiro dia em que o job rodar; nada é preenchido para trás.
 */
@Service
public class FotoCarteira {

    private static final Logger log = LoggerFactory.getLogger(FotoCarteira.class);
    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");

    private final JdbcClient jdbc;
    private final Inadimplencia inadimplencia;
    private final CalendarioDiasUteis calendario;
    private final Clock clock;

    FotoCarteira(JdbcClient jdbc, Inadimplencia inadimplencia, CalendarioDiasUteis calendario, Clock clock) {
        this.jdbc = jdbc;
        this.inadimplencia = inadimplencia;
        this.calendario = calendario;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT1H")
    void agendada() {
        try {
            if (fotografarSeFaltar()) {
                log.info("Foto diária da carteira de inadimplência registrada");
            }
        } catch (RuntimeException e) {
            log.warn("Foto diária da inadimplência falhou ({})", e.getClass().getSimpleName());
        }
    }

    /** Tira a foto de hoje se ainda não houver. Verdadeiro se tirou. */
    @Transactional
    public boolean fotografarSeFaltar() {
        LocalDate hoje = LocalDate.ofInstant(clock.instant(), FUSO);
        boolean existe = jdbc.sql("select count(*) from inad_foto where data = :d")
                        .param("d", hoje)
                        .query(Long.class)
                        .single()
                > 0;
        if (existe) {
            return false;
        }
        fotografar();
        return true;
    }

    /** Refaz a foto de hoje com o estado atual do quadro. */
    @Transactional
    public void fotografar() {
        Inadimplencia.Quadro q = inadimplencia.quadro(Inadimplencia.Filtro.vazio());
        LocalDate hoje = q.hoje();
        boolean util = calendario.diaUtil(hoje);
        record Chave(String coluna, long instituicao, String origem) {}
        Map<Chave, long[]> quantidades = new HashMap<>();
        Map<Chave, BigDecimal> valores = new HashMap<>();
        for (Inadimplencia.Cartao c : q.cartoes()) {
            long inst = c.instituicaoId() == null ? 0 : c.instituicaoId();
            somar(quantidades, valores, new Chave(c.coluna().name(), inst, "TOTAL"), c.totalVencido());
            if (c.totalEmConta().signum() > 0) {
                somar(quantidades, valores, new Chave(c.coluna().name(), inst, "EM_CONTA"), c.totalEmConta());
            }
            if (c.totalGdash().signum() > 0) {
                somar(quantidades, valores, new Chave(c.coluna().name(), inst, "GDASH"), c.totalGdash());
            }
        }
        // Dia sem caso aberto também tem foto (zerada): marca que a carteira foi fotografada.
        Chave zero = new Chave(Coluna.EM_COBRANCA.name(), 0, "TOTAL");
        quantidades.putIfAbsent(zero, new long[1]);
        valores.putIfAbsent(zero, BigDecimal.ZERO);
        jdbc.sql("delete from inad_foto where data = :d").param("d", hoje).update();
        jdbc.sql("delete from inad_foto_contatar where data = :d")
                .param("d", hoje)
                .update();
        Timestamp agora = Timestamp.from(clock.instant());
        quantidades.forEach((k, n) -> jdbc.sql("insert into inad_foto (data, coluna, instituicao_id, origem,"
                        + " quantidade, valor, registrada_em) values (:d, :c, :i, :o, :q, :v, :agora)")
                .param("d", hoje)
                .param("c", k.coluna())
                .param("i", k.instituicao())
                .param("o", k.origem())
                .param("q", n[0])
                .param("v", valores.get(k))
                .param("agora", agora)
                .update());
        if (util) {
            List<Long> contatar = q.cartoes().stream()
                    .filter(c -> c.coluna().cobrancaDiaria())
                    .map(Inadimplencia.Cartao::id)
                    .toList();
            contatar.forEach(id -> jdbc.sql("insert into inad_foto_contatar (data, caso_id) values (:d, :c)")
                    .param("d", hoje)
                    .param("c", id)
                    .update());
        }
    }

    private static <K> void somar(Map<K, long[]> quantidades, Map<K, BigDecimal> valores, K chave, BigDecimal valor) {
        quantidades.computeIfAbsent(chave, k -> new long[1])[0]++;
        valores.merge(chave, valor, BigDecimal::add);
    }
}

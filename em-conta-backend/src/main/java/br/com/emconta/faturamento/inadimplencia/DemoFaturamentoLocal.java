package br.com.emconta.faturamento.inadimplencia;

import br.com.emconta.faturamento.faturas.DadosFatura;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import br.com.emconta.faturamento.faturas.FaturasRegistradas;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
 * Demonstração local (7/8): faturas da concessionária (inserção manual) dos dois últimos meses das UCs ativas da
 * demonstração, e a inadimplência: sincroniza o quadro, põe um caso "Em acordo", atribui responsáveis, confere os
 * avisos no sino e tira a foto do dia. Só com o profile {@code local} e {@code emconta.demo.habilitado=true}; o que
 * já existe fica como está.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "emconta.demo.habilitado", havingValue = "true")
@Order(70)
class DemoFaturamentoLocal implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoFaturamentoLocal.class);
    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");

    private final FaturasRegistradas faturas;
    private final Inadimplencia inadimplencia;
    private final AvisosInadimplencia avisos;
    private final FotoCarteira foto;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final String dominio;

    DemoFaturamentoLocal(
            FaturasRegistradas faturas,
            Inadimplencia inadimplencia,
            AvisosInadimplencia avisos,
            FotoCarteira foto,
            JdbcClient jdbc,
            Clock clock,
            @Value("${emconta.demo.dominio}") String dominio) {
        this.faturas = faturas;
        this.inadimplencia = inadimplencia;
        this.avisos = avisos;
        this.foto = foto;
        this.jdbc = jdbc;
        this.clock = clock;
        this.dominio = dominio;
    }

    @Override
    public void run(ApplicationArguments args) {
        long autor = usuario("admin");
        long financeiro = usuario("financeiro");
        LocalDate hoje = LocalDate.now(clock.withZone(FUSO));

        // Faturas da concessionária: dois meses por UC ativa da demonstração.
        int novas = 0;
        List<Long> ucs = jdbc.sql("select u.id from unidade_consumidora u join associado a on a.id = u.associado_id"
                        + " where a.gdash_id like 'DEMO-%' and a.situacao = 'ATIVO' order by u.id")
                .query(Long.class)
                .list();
        for (long uc : ucs) {
            for (int m = 2; m >= 1; m--) {
                YearMonth competencia = YearMonth.from(hoje.minusMonths(m));
                BigDecimal consumo = BigDecimal.valueOf(280 + (uc % 7) * 20);
                try {
                    faturas.inserirManual(
                            autor,
                            uc,
                            new DadosFatura(
                                    competencia,
                                    new BigDecimal("89.90").add(BigDecimal.valueOf(uc % 9)),
                                    competencia.plusMonths(1).atDay(5),
                                    competencia.atDay(1),
                                    competencia.atEndOfMonth(),
                                    consumo,
                                    consumo.subtract(BigDecimal.valueOf(30)),
                                    new BigDecimal("1.012345")));
                    novas++;
                } catch (FalhaFaturas jaExiste) {
                    // Já registrada (execução anterior): fica como está.
                }
            }
        }

        // Inadimplência: quadro sincronizado, um acordo e responsáveis.
        Inadimplencia.Sincronizacao s = inadimplencia.sincronizar();
        caso("DEMO-C06").ifPresent(c -> {
            if (!"EM_ACORDO".equals(c.get("coluna"))) {
                inadimplencia.mover(
                        autor,
                        numero(c.get("id")),
                        numero(c.get("versao")),
                        new Inadimplencia.Movimento(
                                Coluna.EM_ACORDO,
                                null,
                                new Inadimplencia.AcaoInformada(hoje, null, null, "Acordo de demonstração"),
                                List.of(
                                        new Inadimplencia.ParcelaInformada(hoje.minusDays(3), new BigDecimal("100.00")),
                                        new Inadimplencia.ParcelaInformada(
                                                hoje.plusDays(27), new BigDecimal("100.00"))),
                                false));
            }
        });
        for (String gdash : List.of("DEMO-C03", "DEMO-C05", "DEMO-C08")) {
            caso(gdash).ifPresent(c -> {
                if (c.get("responsavel_id") == null) {
                    inadimplencia.atribuir(autor, numero(c.get("id")), numero(c.get("versao")), financeiro);
                }
            });
        }
        int avisados = avisos.verificar();
        boolean fotografou = foto.fotografarSeFaltar();
        log.info(
                "Demonstração local: {} faturas novas; inadimplência com {} casos abertos; {} avisos; foto do dia {}",
                novas,
                s.abertos(),
                avisados,
                fotografou ? "registrada" : "já existia");
    }

    private Optional<Map<String, Object>> caso(String gdashId) {
        return jdbc
                .sql("select c.id, c.versao, c.coluna, c.responsavel_id from inad_caso c join associado a"
                        + " on a.id = c.associado_id where a.gdash_id = :g and c.situacao = 'ABERTO'")
                .param("g", gdashId)
                .query()
                .listOfRows()
                .stream()
                .findFirst();
    }

    private long usuario(String local) {
        return jdbc.sql("select id from usuario where email = :e")
                .param("e", local + "@" + dominio)
                .query(Long.class)
                .single();
    }

    private static long numero(Object v) {
        return ((Number) v).longValue();
    }
}

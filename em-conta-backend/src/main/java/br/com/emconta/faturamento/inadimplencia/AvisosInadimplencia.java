package br.com.emconta.faturamento.inadimplencia;

import br.com.emconta.associados.InadimplenciaAssociados;
import br.com.emconta.configuracoes.CalendarioDiasUteis;
import br.com.emconta.faturamento.AvisoInadimplencia;
import br.com.emconta.faturamento.AvisoInadimplencia.Tipo;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Avisos no sistema (sino) dos casos de inadimplência, conferidos a cada sincronização:
 *
 * <ul>
 *   <li>promessa de pagamento vencida sem pagamento (lembrete de promessa pendente com a data passada);
 *   <li>parcela do acordo vencida sem o "Pagou" (lembrete de parcela pendente com a data passada);
 *   <li>caso atrasado na régua quando a coluna sugerida é de ação (passou do prazo daquela coluna);
 *   <li>retirada de protesto/negativação a 1 dia útil do prazo e vencida, enquanto a pendência está aberta.
 * </ul>
 *
 * Cada evento avisa uma vez ({@code inad_aviso}, chave única por caso, tipo e evento): a conferência seguinte não
 * repete. O destinatário é o responsável do caso ou, sem responsável, quem tem {@code inadimplencia:tratar} (resolvido
 * no módulo de notificações).
 */
@Service
public class AvisosInadimplencia {

    private static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final Inadimplencia inadimplencia;
    private final InadimplenciaAssociados associados;
    private final CalendarioDiasUteis calendario;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    AvisosInadimplencia(
            JdbcClient jdbc,
            Inadimplencia inadimplencia,
            InadimplenciaAssociados associados,
            CalendarioDiasUteis calendario,
            ApplicationEventPublisher eventos,
            Clock clock) {
        this.jdbc = jdbc;
        this.inadimplencia = inadimplencia;
        this.associados = associados;
        this.calendario = calendario;
        this.eventos = eventos;
        this.clock = clock;
    }

    /** Confere e publica os avisos novos. Devolve quantos foram publicados. */
    @Transactional
    public int verificar() {
        LocalDate hoje = LocalDate.ofInstant(clock.instant(), FUSO);
        int publicados = 0;

        // Promessas e parcelas vencidas (lembretes pendentes de casos abertos).
        for (Map<String, Object> l : jdbc.sql("select l.id, l.tipo, l.data, c.id caso, c.responsavel_id,"
                        + " a.nome from inad_lembrete l join inad_caso c on c.id = l.caso_id"
                        + " join associado a on a.id = c.associado_id where l.concluido_em is null and l.data < :hoje"
                        + " and c.situacao = 'ABERTO' and (l.tipo = 'PROMESSA' or c.coluna = 'EM_ACORDO')")
                .param("hoje", hoje)
                .query()
                .listOfRows()) {
            boolean promessa = "PROMESSA".equals(l.get("tipo"));
            String data = DATA.format(data(l.get("data")));
            publicados += avisar(
                    numero(l.get("caso")),
                    promessa ? Tipo.PROMESSA_VENCIDA : Tipo.PARCELA_VENCIDA,
                    "L" + l.get("id"),
                    (String) l.get("nome"),
                    promessa
                            ? "Promessa de pagamento para " + data + " sem pagamento"
                            : "Parcela do acordo vencida em " + data + " sem o registro \"Pagou\"",
                    responsavel(l.get("responsavel_id")));
        }

        // Atrasado na régua com a coluna sugerida de ação: um aviso por coluna sugerida.
        for (Inadimplencia.Cartao c :
                inadimplencia.quadro(Inadimplencia.Filtro.vazio()).cartoes()) {
            if (c.atrasadoNaRegua() && c.colunaSugerida().acao()) {
                publicados += avisar(
                        c.id(),
                        Tipo.ATRASADO_NA_REGUA,
                        c.colunaSugerida().name(),
                        c.associadoNome(),
                        "D+" + c.dias() + ": passou do prazo de \""
                                + c.colunaSugerida().rotulo() + "\" (está em \""
                                + c.coluna().rotulo() + "\")",
                        c.responsavelId());
            }
        }

        // Retirada de protesto/negativação: 1 dia útil antes do prazo e vencida, com a pendência aberta.
        for (Map<String, Object> r : jdbc.sql("select c.id, c.retirada_prazo, c.retirada_pendencia_id,"
                        + " c.responsavel_id, a.nome from inad_caso c join associado a on a.id = c.associado_id"
                        + " where c.retirada_prazo is not null and c.retirada_pendencia_id is not null"
                        + " and c.retirada_prazo <= :limite")
                .param("limite", hoje.plusDays(15))
                .query()
                .listOfRows()) {
            long pendencia = numero(r.get("retirada_pendencia_id"));
            if (!associados.pendenciaAberta(pendencia)) {
                continue;
            }
            LocalDate prazo = data(r.get("retirada_prazo"));
            Tipo tipo = hoje.isAfter(prazo)
                    ? Tipo.RETIRADA_VENCIDA
                    : calendario.diasUteisEntre(hoje, prazo) <= 1 ? Tipo.RETIRADA_PRAZO : null;
            if (tipo != null) {
                publicados += avisar(
                        numero(r.get("id")),
                        tipo,
                        "P" + pendencia,
                        (String) r.get("nome"),
                        tipo == Tipo.RETIRADA_VENCIDA
                                ? "Prazo da retirada de protesto/negativação venceu em " + DATA.format(prazo)
                                : "Retirada de protesto/negativação vence em " + DATA.format(prazo),
                        responsavel(r.get("responsavel_id")));
            }
        }
        return publicados;
    }

    /** Grava o aviso (único por caso, tipo e chave) e publica só se for novo. */
    private int avisar(long caso, Tipo tipo, String chave, String nome, String detalhe, Long responsavel) {
        int novo = jdbc.sql("insert ignore into inad_aviso (caso_id, tipo, chave, criado_em)"
                        + " values (:caso, :tipo, :chave, :agora)")
                .param("caso", caso)
                .param("tipo", tipo.name())
                .param("chave", chave)
                .param("agora", Timestamp.from(clock.instant()))
                .update();
        if (novo == 0) {
            return 0;
        }
        eventos.publishEvent(new AvisoInadimplencia(caso, tipo, nome, detalhe, responsavel));
        return 1;
    }

    private static long numero(Object valor) {
        return ((Number) valor).longValue();
    }

    private static Long responsavel(Object valor) {
        return valor == null ? null : numero(valor);
    }

    private static LocalDate data(Object valor) {
        return valor instanceof LocalDate d ? d : ((java.sql.Date) valor).toLocalDate();
    }
}

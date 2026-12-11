package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.faturamento.faturas.FalhaFaturas;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relatório de revisão do administrador ({@code auditoria:consultar-financeiro}): as ações financeiras feitas por
 * pessoas que pedem uma segunda olhada — cancelamento de cobrança, mudança de vencimento, baixa manual de cobrança do
 * GDASH e, na inadimplência, retrocesso no quadro, exclusão da usina, acordo, retirada de protesto/negativação e
 * prescrição — com autor, data, valor e motivo. Lê as trilhas que já existem (somente inclusão); não grava nada.
 */
@Service
@Transactional(readOnly = true)
public class RevisaoFinanceira {

    public static final int TAMANHO_MAXIMO = 200;
    static final ZoneId FUSO = ZoneId.of("America/Campo_Grande");

    public enum Tipo {
        CANCELAMENTO_COBRANCA,
        VENCIMENTO_ALTERADO,
        BAIXA_MANUAL_GDASH,
        /** Caso de inadimplência movido para trás no quadro (com justificativa). */
        RETROCESSO_INADIMPLENCIA,
        /** Exclusão da usina por inadimplência (marca "Descadastrar" com o motivo inadimplência). */
        EXCLUSAO_USINA,
        /** Acordo registrado no caso de inadimplência (valor: total das parcelas). */
        ACORDO_INADIMPLENCIA,
        /** Retirada de protesto ou de negativação registrada no caso. */
        RETIRADA_PROTESTO_NEGATIVACAO,
        /** Mudança confirmada para "Prescrito". */
        PRESCRICAO
    }

    /** Período em datas locais (Campo Grande), inclusive; usuário opcional. */
    public record Filtro(LocalDate de, LocalDate ate, Long usuarioId, List<Tipo> tipos) {}

    /**
     * Uma ação. Referência: código da cobrança do Em Conta ou id da cobrança no GDASH. Motivo: o texto informado (no
     * vencimento, que não pede motivo, vai a mudança de data).
     */
    public record Registro(
            Tipo tipo,
            Instant ocorridoEm,
            long autorId,
            long associadoId,
            String associadoNome,
            String referencia,
            BigDecimal valor,
            String motivo) {}

    public record Pagina(List<Registro> itens, long total) {}

    private static final String UNIAO = "select * from ("
            + " select case e.tipo when 'CANCELADA' then 'CANCELAMENTO_COBRANCA' else 'VENCIMENTO_ALTERADO' end tipo,"
            + "  e.ocorrido_em, e.autor_usuario_id autor, c.associado_id, a.nome associado_nome, c.codigo referencia,"
            + "  c.valor, e.detalhe motivo, e.id ordem"
            + " from cobranca_evento e join cobranca c on c.id = e.cobranca_id join associado a on a.id = c.associado_id"
            + " where e.tipo in ('CANCELADA', 'VENCIMENTO_ALTERADO') and e.autor_usuario_id is not null"
            + " union all"
            + " select 'BAIXA_MANUAL_GDASH', e.ocorrido_em, e.autor_usuario_id, g.associado_id, a.nome, g.gdash_id,"
            + "  g.baixa_manual_valor, g.baixa_manual_observacao, e.id"
            + " from cobranca_gdash_evento e join cobranca_gdash g on g.id = e.cobranca_gdash_id"
            + " join associado a on a.id = g.associado_id"
            + " where e.tipo = 'BAIXA_MANUAL' and e.autor_usuario_id is not null"
            + " union all"
            + " select case when e.tipo = 'MOVIMENTO' then 'RETROCESSO_INADIMPLENCIA'"
            + "  when e.acao = 'EXCLUSAO_USINA' then 'EXCLUSAO_USINA' when e.acao = 'ACORDO' then 'ACORDO_INADIMPLENCIA'"
            + "  when e.acao = 'PRESCRICAO' then 'PRESCRICAO' else 'RETIRADA_PROTESTO_NEGATIVACAO' end,"
            + "  e.ocorrido_em, e.autor_usuario_id, k.associado_id, a.nome, concat('CASO-', k.id), e.valor,"
            + "  case when e.tipo = 'MOVIMENTO' then concat(e.coluna_de, '>', e.coluna_para, '>', coalesce(e.detalhe, ''))"
            + "  else e.detalhe end, e.id"
            + " from inad_evento e join inad_caso k on k.id = e.caso_id join associado a on a.id = k.associado_id"
            + " where e.autor_usuario_id is not null and ((e.tipo = 'MOVIMENTO' and e.retrocesso)"
            + "  or (e.tipo = 'ACAO' and e.acao in ('EXCLUSAO_USINA', 'ACORDO', 'PRESCRICAO', 'RETIRADA_PROTESTO',"
            + "  'RETIRADA_NEGATIVACAO')))"
            + ") r where r.ocorrido_em >= :inicio and r.ocorrido_em < :fim";

    private final JdbcClient jdbc;

    RevisaoFinanceira(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Pagina listar(Filtro filtro, int pagina, int tamanho) {
        Consulta q = consulta(filtro);
        long total = q.aplicar(jdbc.sql("select count(*) from (" + q.sql() + ") t"))
                .query(Long.class)
                .single();
        List<Registro> itens = q.aplicar(jdbc.sql(
                        q.sql() + " order by r.ocorrido_em desc, r.ordem desc limit :limite offset :deslocamento"))
                .param("limite", tamanho)
                .param("deslocamento", (long) pagina * tamanho)
                .query(RevisaoFinanceira::registro)
                .list();
        return new Pagina(itens, total);
    }

    /** Todos os registros do filtro, do mais recente ao mais antigo, para a exportação. */
    public List<Registro> todos(Filtro filtro) {
        Consulta q = consulta(filtro);
        return q.aplicar(jdbc.sql(q.sql() + " order by r.ocorrido_em desc, r.ordem desc"))
                .query(RevisaoFinanceira::registro)
                .list();
    }

    private record Consulta(String sql, Map<String, Object> params) {
        JdbcClient.StatementSpec aplicar(JdbcClient.StatementSpec spec) {
            params.forEach(spec::param);
            return spec;
        }
    }

    private static Consulta consulta(Filtro f) {
        if (f.de() == null || f.ate() == null) {
            throw FalhaFaturas.camposInvalidos(Map.of("periodo", "Informe o período (de e até)."));
        }
        if (f.ate().isBefore(f.de())) {
            throw FalhaFaturas.camposInvalidos(Map.of("periodo", "A data final é anterior à inicial."));
        }
        StringBuilder sql = new StringBuilder(UNIAO);
        Map<String, Object> params = new java.util.HashMap<>();
        params.put("inicio", Timestamp.from(f.de().atStartOfDay(FUSO).toInstant()));
        params.put("fim", Timestamp.from(f.ate().plusDays(1).atStartOfDay(FUSO).toInstant()));
        if (f.usuarioId() != null) {
            sql.append(" and r.autor = :usuario");
            params.put("usuario", f.usuarioId());
        }
        if (f.tipos() != null && !f.tipos().isEmpty()) {
            sql.append(" and r.tipo in (:tipos)");
            params.put("tipos", f.tipos().stream().map(Enum::name).toList());
        }
        return new Consulta(sql.toString(), params);
    }

    private static Registro registro(java.sql.ResultSet rs, int linha) throws java.sql.SQLException {
        Tipo tipo = Tipo.valueOf(rs.getString("tipo"));
        String motivo = rs.getString("motivo");
        if (tipo == Tipo.RETROCESSO_INADIMPLENCIA && motivo != null) {
            // "DE>PARA>justificativa" → "De → Para: justificativa", com os rótulos das colunas.
            String[] partes = motivo.split(">", 3);
            if (partes.length == 3) {
                motivo = rotulo(partes[0]) + " → " + rotulo(partes[1]) + ": " + partes[2];
            }
        }
        return new Registro(
                tipo,
                rs.getTimestamp("ocorrido_em").toInstant(),
                rs.getLong("autor"),
                rs.getLong("associado_id"),
                rs.getString("associado_nome"),
                rs.getString("referencia"),
                rs.getBigDecimal("valor"),
                motivo);
    }

    private static String rotulo(String coluna) {
        try {
            return br.com.emconta.faturamento.inadimplencia.Coluna.valueOf(coluna)
                    .rotulo();
        } catch (IllegalArgumentException e) {
            return coluna;
        }
    }

    /** CSV com BOM e ";" (abre direto no Excel), protegido contra fórmula. */
    public static String csv(List<Registro> registros, Map<Long, String> nomes) {
        StringBuilder csv = new StringBuilder("﻿tipo;data_hora;autor;associado;referencia;valor;motivo\n");
        for (Registro r : registros) {
            csv.append(r.tipo().name())
                    .append(';')
                    .append(r.ocorridoEm().atZone(FUSO).toLocalDateTime().withNano(0))
                    .append(';')
                    .append(celula(nomes.getOrDefault(r.autorId(), "Usuário #" + r.autorId())))
                    .append(';')
                    .append(celula(r.associadoNome()))
                    .append(';')
                    .append(celula(r.referencia()))
                    .append(';')
                    .append(r.valor() == null ? "" : r.valor().toPlainString().replace('.', ','))
                    .append(';')
                    .append(celula(r.motivo()))
                    .append('\n');
        }
        return csv.toString();
    }

    private static String celula(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.matches("^[=+\\-@].*") ? "'" + texto : texto;
        return t.contains(";") || t.contains("\"") || t.contains("\n") ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }
}

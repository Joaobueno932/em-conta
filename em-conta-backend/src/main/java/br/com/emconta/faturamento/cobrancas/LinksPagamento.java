package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.faturamento.faturas.FalhaFaturas;
import br.com.emconta.integracoes.FalhaS360;
import br.com.emconta.integracoes.PagamentosS360;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;

/**
 * Links de pagamento só Pix (renegociação e avulso). Cartão existe na Solução 360 mas está fora do escopo atual.
 * A renegociação apenas registra as cobranças de origem: baixa ou substituição delas quando o link é pago segue em
 * aberto (as telas sinalizam).
 */
@Service
public class LinksPagamento {

    public enum Finalidade {
        RENEGOCIACAO,
        AVULSA
    }

    public record Link(
            long id,
            String codigo,
            long associadoId,
            Finalidade finalidade,
            BigDecimal valor,
            String descricao,
            LocalDate validoAte,
            String guid,
            String pixCopiaCola,
            String situacao,
            boolean pago,
            String falhaMotivo,
            String cobrancasOrigem,
            Instant criadoEm,
            long criadoPor) {}

    private final JdbcClient jdbc;
    private final PagamentosS360 s360;
    private final RegistroCobrancas registro;
    private final Clock clock;

    LinksPagamento(JdbcClient jdbc, PagamentosS360 s360, RegistroCobrancas registro, Clock clock) {
        this.jdbc = jdbc;
        this.s360 = s360;
        this.registro = registro;
        this.clock = clock;
    }

    public long criar(
            long ator,
            long associadoId,
            Finalidade finalidade,
            BigDecimal valor,
            String descricao,
            LocalDate validoAte,
            List<Long> cobrancas) {
        if (finalidade == null || valor == null || valor.signum() <= 0 || valor.scale() > 2) {
            throw FalhaFaturas.camposInvalidos(Map.of("valor", "Informe um valor positivo, com até 2 casas."));
        }
        if (validoAte == null || validoAte.isBefore(LocalDate.now(clock))) {
            throw FalhaFaturas.camposInvalidos(Map.of("validoAte", "Informe a validade a partir de hoje."));
        }
        String texto = descricao == null ? "" : descricao.strip();
        if (texto.isEmpty() || texto.length() > 300) {
            throw FalhaFaturas.camposInvalidos(Map.of("descricao", "Descreva o link (até 300 caracteres)."));
        }
        List<Long> origem = cobrancas == null ? List.of() : cobrancas;
        if (finalidade == Finalidade.RENEGOCIACAO && origem.isEmpty()) {
            throw FalhaFaturas.camposInvalidos(Map.of("cobrancas", "Informe as cobranças vencidas renegociadas."));
        }
        String codigos = origem.isEmpty()
                ? null
                : String.join(
                        ", ",
                        origem.stream()
                                .map(id -> registro.exigir(id))
                                .peek(c -> {
                                    if (c.associadoId() != associadoId) {
                                        throw FalhaFaturas.camposInvalidos(
                                                Map.of("cobrancas", "Cobrança de outro associado."));
                                    }
                                })
                                .map(Cobrancas.Cobranca::codigo)
                                .toList());
        String pessoa = registro.pessoaS360(associadoId)
                .orElseThrow(() -> FalhaFaturas.conflito(
                        "PAGADOR_SEM_CADASTRO_S360",
                        "O associado ainda não tem cadastro na Solução 360 (é criado na primeira cobrança).",
                        null));
        Instant agora = clock.instant();
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        jdbc.sql("insert into link_pagamento (associado_id, finalidade, valor, descricao, valido_ate, situacao,"
                        + " cobrancas_origem, criado_em, criado_por) values (:a, :f, :v, :d, :ate, 'ATIVO', :o, :agora,"
                        + " :ator)")
                .param("a", associadoId)
                .param("f", finalidade.name())
                .param("v", valor)
                .param("d", texto)
                .param("ate", validoAte)
                .param("o", codigos)
                .param("agora", Timestamp.from(agora))
                .param("ator", ator)
                .update(chave);
        long id = chave.getKey().longValue();
        jdbc.sql("update link_pagamento set codigo = :c where id = :id")
                .param("c", "LNK-%04d".formatted(id))
                .param("id", id)
                .update();
        try {
            PagamentosS360.LinkPix pix =
                    s360.criarLinkPix(new PagamentosS360.NovoLinkPix(pessoa, valor, texto, validoAte));
            jdbc.sql("update link_pagamento set guid = :g, pix_copia_cola = :p, pix_tx_id = :t where id = :id")
                    .param("g", pix.guid())
                    .param("p", pix.pixCopiaCola())
                    .param("t", pix.pixTxId())
                    .param("id", id)
                    .update();
        } catch (FalhaS360 f) {
            jdbc.sql("update link_pagamento set situacao = 'FALHA', falha_motivo = :m where id = :id")
                    .param("m", f.resumo())
                    .param("id", id)
                    .update();
        }
        return id;
    }

    /** Atualiza a situação do Pix na Solução 360 e expira os vencidos. */
    public Link consultar(long id) {
        Link l = obter(id).orElseThrow(LinksPagamento::naoEncontrado);
        if (l.guid() != null && !l.pago() && "ATIVO".equals(l.situacao())) {
            try {
                String situacao = s360.situacaoPix(l.guid());
                boolean pago = situacao != null && situacao.toUpperCase().contains("PAG");
                jdbc.sql("update link_pagamento set pago = :p, consultado_em = :agora where id = :id")
                        .param("p", pago)
                        .param("agora", Timestamp.from(clock.instant()))
                        .param("id", id)
                        .update();
            } catch (FalhaS360 f) {
                throw FalhaFaturas.de(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "S360_INDISPONIVEL",
                        "Solução 360 indisponível; tente de novo.",
                        null);
            }
        }
        jdbc.sql("update link_pagamento set situacao = 'EXPIRADO' where id = :id and situacao = 'ATIVO' and not pago"
                        + " and valido_ate < :hoje")
                .param("id", id)
                .param("hoje", LocalDate.now(clock))
                .update();
        return obter(id).orElseThrow();
    }

    public Optional<Link> obter(long id) {
        return jdbc.sql("select * from link_pagamento where id = :id")
                .param("id", id)
                .query(LinksPagamento::link)
                .optional();
    }

    public List<Link> listar(String busca, String situacao, Finalidade finalidade) {
        StringBuilder sql = new StringBuilder(
                "select l.* from link_pagamento l join associado a on a.id = l.associado_id" + " where 1 = 1");
        Map<String, Object> p = new java.util.HashMap<>();
        if (busca != null && busca.strip().length() >= 2) {
            sql.append(" and (a.nome like :b escape '!' or l.codigo like :b escape '!')");
            p.put("b", "%" + busca.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        if (situacao != null) {
            sql.append(" and l.situacao = :s");
            p.put("s", situacao);
        }
        if (finalidade != null) {
            sql.append(" and l.finalidade = :f");
            p.put("f", finalidade.name());
        }
        sql.append(" order by l.criado_em desc, l.id desc limit 500");
        return jdbc.sql(sql.toString()).params(p).query(LinksPagamento::link).list();
    }

    private static FalhaFaturas naoEncontrado() {
        return FalhaFaturas.naoEncontrado("LINK_NAO_ENCONTRADO", "Link não encontrado.");
    }

    private static Link link(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Link(
                rs.getLong("id"),
                rs.getString("codigo"),
                rs.getLong("associado_id"),
                Finalidade.valueOf(rs.getString("finalidade")),
                rs.getBigDecimal("valor"),
                rs.getString("descricao"),
                rs.getObject("valido_ate", LocalDate.class),
                rs.getString("guid"),
                rs.getString("pix_copia_cola"),
                rs.getString("situacao"),
                rs.getBoolean("pago"),
                rs.getString("falha_motivo"),
                rs.getString("cobrancas_origem"),
                rs.getTimestamp("criado_em").toInstant(),
                rs.getLong("criado_por"));
    }
}

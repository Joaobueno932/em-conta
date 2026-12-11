package br.com.emconta.associados.cadastro;

import br.com.emconta.associados.MarcaNegativacao;
import br.com.emconta.associados.MotivoDescadastrar;
import br.com.emconta.associados.SituacaoAssociado;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Categoria;
import br.com.emconta.associados.cadastro.PendenciasCadastro.Regra;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Situação do ciclo e dados comerciais do associado (desconto, investidor, negativação e a marca "Descadastrar"),
 * editados à parte da ficha, como o modelo comercial. Toda troca confere a versão da ficha e entra no histórico.
 *
 * <ul>
 *   <li>ATIVO chega sozinho com a primeira cobrança da Em Conta ({@link #ativarPelaPrimeiraCobranca}).
 *   <li>BENEMERITO não pode ter UC vinculada a usina nem cobrança da Em Conta.
 *   <li>"Descadastrar" abre a pendência do rateio; sai (e a pendência fecha) quando o associado fica INATIVO.
 * </ul>
 */
@Component
public class DadosComerciaisAssociado {

    public static final BigDecimal DESCONTO_MAXIMO = new BigDecimal("99.99");

    private final JdbcClient jdbc;
    private final HistoricoCadastro historico;
    private final PendenciasCadastro pendencias;
    private final Clock clock;

    DadosComerciaisAssociado(JdbcClient jdbc, HistoricoCadastro historico, PendenciasCadastro pendencias, Clock clock) {
        this.jdbc = jdbc;
        this.historico = historico;
        this.pendencias = pendencias;
        this.clock = clock;
    }

    /** Dados que vieram do GDASH; só referência (nulo para cadastro feito no sistema). */
    public record OrigemGdash(
            String gdashId,
            Instant importadoEm,
            String situacaoGdash,
            String emailConcessionaria,
            BigDecimal valorFaturaLocacao) {}

    public record Dados(
            SituacaoAssociado situacao,
            Instant situacaoDesde,
            BigDecimal descontoPercentual,
            Long instituicaoId,
            String instituicaoNome,
            List<MarcaNegativacao> negativacao,
            LocalDate negativadoEm,
            boolean descadastrar,
            MotivoDescadastrar motivoDescadastrar,
            String motivoSaida,
            LocalDate saidaAssinadaEm,
            String representanteNome,
            String representanteCpf,
            LocalDate captadoEm,
            LocalDate assinadoEm,
            LocalDate ativadoEm,
            String origemDetalhe,
            OrigemGdash gdash) {}

    @Transactional(readOnly = true)
    public Dados obter(long associadoId) {
        return jdbc.sql("select a.situacao, a.situacao_desde, a.desconto_percentual, a.instituicao_id, i.nome inome,"
                        + " a.negativacao, a.negativado_em, a.descadastrar, a.descadastrar_motivo, a.motivo_saida,"
                        + " a.saida_assinada_em,"
                        + " a.representante_nome, a.representante_cpf, a.captado_em, a.assinado_em, a.ativado_em,"
                        + " a.origem_detalhe, a.gdash_id, a.importado_gdash_em, a.situacao_gdash,"
                        + " a.email_concessionaria, a.valor_fatura_locacao from associado a left join instituicao i"
                        + " on i.id = a.instituicao_id where a.id = :id")
                .param("id", associadoId)
                .query(DadosComerciaisAssociado::dados)
                .optional()
                .orElseThrow(CadastroAssociados::associadoNaoEncontrado);
    }

    private static Dados dados(ResultSet rs, int n) throws SQLException {
        Timestamp desde = rs.getTimestamp("situacao_desde");
        Timestamp importado = rs.getTimestamp("importado_gdash_em");
        String gdashId = rs.getString("gdash_id");
        return new Dados(
                SituacaoAssociado.valueOf(rs.getString("situacao")),
                desde == null ? null : desde.toInstant(),
                rs.getBigDecimal("desconto_percentual"),
                rs.getObject("instituicao_id", Long.class),
                rs.getString("inome"),
                marcas(rs.getString("negativacao")),
                data(rs.getDate("negativado_em")),
                rs.getBoolean("descadastrar"),
                rs.getString("descadastrar_motivo") == null
                        ? null
                        : MotivoDescadastrar.valueOf(rs.getString("descadastrar_motivo")),
                rs.getString("motivo_saida"),
                data(rs.getDate("saida_assinada_em")),
                rs.getString("representante_nome"),
                rs.getString("representante_cpf"),
                data(rs.getDate("captado_em")),
                data(rs.getDate("assinado_em")),
                data(rs.getDate("ativado_em")),
                rs.getString("origem_detalhe"),
                gdashId == null
                        ? null
                        : new OrigemGdash(
                                gdashId,
                                importado == null ? null : importado.toInstant(),
                                rs.getString("situacao_gdash"),
                                rs.getString("email_concessionaria"),
                                rs.getBigDecimal("valor_fatura_locacao")));
    }

    // ------------------------------------------------------------------ situação

    /** Troca manual da situação, conferindo a versão da ficha lida. */
    @Transactional
    public void alterarSituacao(long autor, long associadoId, long versao, SituacaoAssociado nova) {
        if (nova == null) {
            throw FalhaCadastro.campoInvalido("situacao", "Escolha a situação.");
        }
        Dados atual = travar(associadoId);
        if (atual.situacao() == nova) {
            conferirVersao(associadoId, versao);
            return;
        }
        if (nova == SituacaoAssociado.BENEMERITO) {
            exigirSemRateioNemCobranca(associadoId);
        }
        aplicarSituacao(autor, associadoId, versao, atual, nova, null);
    }

    /**
     * Primeira cobrança da Em Conta emitida: o associado aguardando ativação fica ATIVO. Roda na transação da emissão;
     * nada muda nas demais situações.
     */
    @Transactional
    public void ativarPelaPrimeiraCobranca(long autor, long associadoId) {
        Dados atual = travar(associadoId);
        if (atual.situacao() != SituacaoAssociado.CADASTRADO) {
            return;
        }
        aplicarSituacao(autor, associadoId, null, atual, SituacaoAssociado.ATIVO, "Primeira cobrança da Em Conta");
    }

    /**
     * Grava a situação. {@code versao} nula: sem conferência (troca do sistema). Ao ficar INATIVO, a marca
     * "Descadastrar" sai e a pendência do rateio fecha.
     */
    void aplicarSituacao(
            long autor, long associadoId, Long versao, Dados atual, SituacaoAssociado nova, String motivo) {
        Instant agora = clock.instant();
        boolean tiraDescadastrar = nova == SituacaoAssociado.INATIVO && atual.descadastrar();
        int alterados = jdbc.sql("update associado set situacao = :s, situacao_desde = :agora,"
                        + " descadastrar = if(:tira, false, descadastrar),"
                        + " descadastrar_motivo = if(:tira, null, descadastrar_motivo), atualizado_em = :agora,"
                        + " atualizado_por = :autor, versao = versao + 1 where id = :id"
                        + (versao == null ? "" : " and versao = :versao"))
                .param("s", nova.name())
                .param("agora", Timestamp.from(agora))
                .param("tira", tiraDescadastrar)
                .param("autor", autor)
                .param("id", associadoId)
                .params(versao == null ? java.util.Map.of() : java.util.Map.of("versao", versao))
                .update();
        if (alterados == 0) {
            throw FalhaCadastro.conflitoConcorrente();
        }
        HistoricoCadastro.Diferencas diferencas = new HistoricoCadastro.Diferencas()
                .comparar("situacao", atual.situacao().rotulo(), nova.rotulo());
        if (motivo != null) {
            diferencas.comparar("motivo", null, motivo);
        }
        if (tiraDescadastrar) {
            diferencas.comparar("descadastrar", "Sim", "Não");
        }
        historico.registrar(associadoId, null, null, null, AcaoHistorico.SITUACAO_ALTERADA, autor, diferencas);
        if (tiraDescadastrar) {
            pendencias.fecharAutomatica(associadoId, Regra.DESCADASTRAR, "Saída concluída: o associado ficou inativo.");
        }
    }

    private void exigirSemRateioNemCobranca(long associadoId) {
        long vinculos = jdbc.sql("select count(*) from vinculo_uc_usina where associado_id = :a and fim is null")
                .param("a", associadoId)
                .query(Long.class)
                .single();
        if (vinculos > 0) {
            throw FalhaCadastro.regraViolada(
                    "BENEMERITO_COM_USINA",
                    "Associado benemérito não entra no rateio: encerre os vínculos das UCs com usinas antes.");
        }
        long cobrancas = jdbc.sql("select count(*) from cobranca where associado_id = :a and situacao not in"
                        + " ('CANCELADA', 'FALHA', 'PAGA', 'RENEGOCIADA')")
                .param("a", associadoId)
                .query(Long.class)
                .single();
        if (cobrancas > 0) {
            throw FalhaCadastro.regraViolada(
                    "BENEMERITO_COM_COBRANCA",
                    "Associado benemérito não recebe cobrança: há cobranças da Em Conta em aberto.");
        }
    }

    // ------------------------------------------------------------------ dados comerciais

    public record Alteracao(
            BigDecimal descontoPercentual,
            Long instituicaoId,
            Set<MarcaNegativacao> negativacao,
            LocalDate negativadoEm,
            boolean descadastrar) {}

    @Transactional
    public void alterar(long autor, long associadoId, long versao, Alteracao alteracao) {
        Dados atual = travar(associadoId);
        BigDecimal desconto = validarDesconto(alteracao.descontoPercentual());
        if (alteracao.instituicaoId() != null && !instituicaoExiste(alteracao.instituicaoId())) {
            throw FalhaCadastro.campoInvalido("instituicaoId", "Instituição não encontrada.");
        }
        Set<MarcaNegativacao> marcas =
                alteracao.negativacao() == null || alteracao.negativacao().isEmpty()
                        ? EnumSet.noneOf(MarcaNegativacao.class)
                        : EnumSet.copyOf(alteracao.negativacao());
        LocalDate negativadoEm = alteracao.negativadoEm();
        if (negativadoEm != null && negativadoEm.isAfter(LocalDate.now(clock))) {
            throw FalhaCadastro.campoInvalido("negativadoEm", "A data de negativação não pode ser futura.");
        }
        if (alteracao.descadastrar() && atual.situacao() == SituacaoAssociado.INATIVO) {
            throw FalhaCadastro.campoInvalido(
                    "descadastrar", "O associado inativo já saiu: a marca \"Descadastrar\" não se aplica.");
        }
        gravar(
                autor,
                associadoId,
                versao,
                atual,
                desconto,
                alteracao.instituicaoId(),
                marcas,
                negativadoEm,
                alteracao.descadastrar());
    }

    /** Grava e registra a diferença. {@code versao} nula: sem conferência (importação). */
    void gravar(
            long autor,
            long associadoId,
            Long versao,
            Dados atual,
            BigDecimal desconto,
            Long instituicaoId,
            Set<MarcaNegativacao> marcas,
            LocalDate negativadoEm,
            boolean descadastrar) {
        String negativacao = texto(marcas);
        HistoricoCadastro.Diferencas diferencas = new HistoricoCadastro.Diferencas()
                .comparar("descontoPercentual", percentual(atual.descontoPercentual()), percentual(desconto))
                .comparar("instituicao", nomeInstituicao(atual.instituicaoId()), nomeInstituicao(instituicaoId))
                .comparar("negativacao", rotulos(atual.negativacao()), rotulos(marcas))
                .comparar(
                        "negativadoEm",
                        atual.negativadoEm() == null
                                ? null
                                : atual.negativadoEm().toString(),
                        negativadoEm == null ? null : negativadoEm.toString())
                .comparar("descadastrar", atual.descadastrar() ? "Sim" : "Não", descadastrar ? "Sim" : "Não");
        if (diferencas.vazia()) {
            if (versao != null) {
                conferirVersao(associadoId, versao);
            }
            return;
        }
        Instant agora = clock.instant();
        int alterados = jdbc.sql("update associado set desconto_percentual = :d, instituicao_id = :i,"
                        + " negativacao = :n, negativado_em = :ne, descadastrar = :dc,"
                        + " descadastrar_motivo = if(:dc, coalesce(descadastrar_motivo, 'CANCELAMENTO'), null),"
                        + " atualizado_em = :agora,"
                        + " atualizado_por = :autor, versao = versao + 1 where id = :id"
                        + (versao == null ? "" : " and versao = :versao"))
                .param("d", desconto)
                .param("i", instituicaoId)
                .param("n", negativacao)
                .param("ne", negativadoEm)
                .param("dc", descadastrar)
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("id", associadoId)
                .params(versao == null ? java.util.Map.of() : java.util.Map.of("versao", versao))
                .update();
        if (alterados == 0) {
            throw FalhaCadastro.conflitoConcorrente();
        }
        historico.registrar(associadoId, null, null, null, AcaoHistorico.DADOS_COMERCIAIS_ALTERADOS, autor, diferencas);
        if (descadastrar && !atual.descadastrar()) {
            pendencias.abrirAutomatica(
                    associadoId,
                    Categoria.RATEIO,
                    Regra.DESCADASTRAR,
                    null,
                    "Descadastrar: notificar a Energisa e parar a compensação (o associado pediu cancelamento e"
                            + " assinou o termo)");
        } else if (!descadastrar && atual.descadastrar()) {
            pendencias.fecharAutomatica(associadoId, Regra.DESCADASTRAR, "Marca \"Descadastrar\" retirada.");
        }
    }

    // ------------------------------------------------------------------ inadimplência

    /**
     * Exclusão da usina pela régua de cobrança: aplica a marca "Descadastrar" com o motivo INADIMPLENCIA e abre a
     * pendência do rateio (a mesma do cancelamento, com a referência INADIMPLENCIA). Nada muda se o associado já está
     * inativo ou já marcado (o motivo existente fica). Devolve se a marca foi aplicada agora.
     */
    @Transactional
    public boolean descadastrarPorInadimplencia(long autor, long associadoId, String detalhe) {
        Dados atual = travar(associadoId);
        if (atual.descadastrar() || atual.situacao() == SituacaoAssociado.INATIVO) {
            return false;
        }
        Instant agora = clock.instant();
        jdbc.sql("update associado set descadastrar = true, descadastrar_motivo = 'INADIMPLENCIA',"
                        + " atualizado_em = :agora, atualizado_por = :autor, versao = versao + 1 where id = :id")
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("id", associadoId)
                .update();
        historico.registrar(
                associadoId,
                null,
                null,
                detalhe == null ? null : limitar(detalhe, 200),
                AcaoHistorico.DADOS_COMERCIAIS_ALTERADOS,
                autor,
                new HistoricoCadastro.Diferencas()
                        .comparar("descadastrar", "Não", "Sim")
                        .comparar("motivoDescadastrar", null, MotivoDescadastrar.INADIMPLENCIA.rotulo()));
        pendencias.abrirAutomatica(
                associadoId,
                Categoria.RATEIO,
                Regra.DESCADASTRAR,
                MotivoDescadastrar.INADIMPLENCIA.name(),
                "Descadastrar por inadimplência: notificar a Energisa e parar a compensação (exclusão da usina pela"
                        + " régua de cobrança)");
        return true;
    }

    /**
     * Marcas de negativação ajustadas por uma ação registrada no caso de inadimplência (protesto, SCPC, ajuizamento e
     * as retiradas). A data de negativação passa a ser a da ação quando entra uma marca, e sai quando não resta
     * nenhuma. Entra no histórico; nada muda se as marcas ficam iguais.
     */
    @Transactional
    public void ajustarMarcas(
            long autor,
            long associadoId,
            Set<MarcaNegativacao> incluir,
            Set<MarcaNegativacao> retirar,
            LocalDate data,
            String detalhe) {
        Dados atual = travar(associadoId);
        Set<MarcaNegativacao> marcas = atual.negativacao().isEmpty()
                ? EnumSet.noneOf(MarcaNegativacao.class)
                : EnumSet.copyOf(atual.negativacao());
        marcas.addAll(incluir);
        marcas.removeAll(retirar);
        if (marcas.equals(Set.copyOf(atual.negativacao()))) {
            return;
        }
        LocalDate negativadoEm = marcas.isEmpty() ? null : incluir.isEmpty() ? atual.negativadoEm() : data;
        Instant agora = clock.instant();
        jdbc.sql("update associado set negativacao = :n, negativado_em = :ne, atualizado_em = :agora,"
                        + " atualizado_por = :autor, versao = versao + 1 where id = :id")
                .param("n", texto(marcas))
                .param("ne", negativadoEm)
                .param("agora", Timestamp.from(agora))
                .param("autor", autor)
                .param("id", associadoId)
                .update();
        historico.registrar(
                associadoId,
                null,
                null,
                detalhe == null ? null : limitar(detalhe, 200),
                AcaoHistorico.DADOS_COMERCIAIS_ALTERADOS,
                autor,
                new HistoricoCadastro.Diferencas()
                        .comparar("negativacao", rotulos(atual.negativacao()), rotulos(marcas))
                        .comparar(
                                "negativadoEm",
                                atual.negativadoEm() == null
                                        ? null
                                        : atual.negativadoEm().toString(),
                                negativadoEm == null ? null : negativadoEm.toString()));
    }

    private static String limitar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }

    static BigDecimal validarDesconto(BigDecimal desconto) {
        if (desconto == null) {
            return null;
        }
        if (desconto.signum() < 0
                || desconto.compareTo(DESCONTO_MAXIMO) > 0
                || desconto.stripTrailingZeros().scale() > 2) {
            throw FalhaCadastro.campoInvalido(
                    "descontoPercentual", "Informe o desconto de 0 a 99,99%, com até duas casas decimais.");
        }
        return desconto.setScale(2, java.math.RoundingMode.UNNECESSARY);
    }

    // ------------------------------------------------------------------ apoio

    /** Trava o associado e lê os dados atuais. */
    Dados travar(long associadoId) {
        jdbc.sql("select id from associado where id = :id for update")
                .param("id", associadoId)
                .query(Long.class)
                .optional()
                .orElseThrow(CadastroAssociados::associadoNaoEncontrado);
        return obter(associadoId);
    }

    private void conferirVersao(long associadoId, long versao) {
        long atual = jdbc.sql("select versao from associado where id = :id")
                .param("id", associadoId)
                .query(Long.class)
                .single();
        if (atual != versao) {
            throw FalhaCadastro.conflitoConcorrente();
        }
    }

    private boolean instituicaoExiste(long id) {
        return jdbc.sql("select count(*) from instituicao where id = :id")
                        .param("id", id)
                        .query(Long.class)
                        .single()
                > 0;
    }

    private String nomeInstituicao(Long id) {
        if (id == null) {
            return null;
        }
        return jdbc.sql("select nome from instituicao where id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .orElse("Instituição #" + id);
    }

    static List<MarcaNegativacao> marcas(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return Arrays.stream(texto.split(","))
                .map(MarcaNegativacao::valueOf)
                .sorted()
                .toList();
    }

    static String texto(Set<MarcaNegativacao> marcas) {
        if (marcas == null || marcas.isEmpty()) {
            return null;
        }
        return marcas.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }

    private static String rotulos(java.util.Collection<MarcaNegativacao> marcas) {
        if (marcas == null || marcas.isEmpty()) {
            return null;
        }
        return marcas.stream().sorted().map(MarcaNegativacao::rotulo).collect(Collectors.joining(", "));
    }

    private static String percentual(BigDecimal valor) {
        return valor == null ? null : valor.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    }

    private static LocalDate data(Date data) {
        return data == null ? null : data.toLocalDate();
    }
}

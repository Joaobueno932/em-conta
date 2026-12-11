package br.com.emconta.associados;

import br.com.emconta.associados.cadastro.DadosComerciaisAssociado;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * API pública do ciclo do associado para outros módulos: situação, desconto próprio e regras de rateio (benemérito e
 * locação).
 */
@Component
public class CicloAssociados {

    private final JdbcClient jdbc;
    private final DadosComerciaisAssociado dados;

    CicloAssociados(JdbcClient jdbc, DadosComerciaisAssociado dados) {
        this.jdbc = jdbc;
        this.dados = dados;
    }

    @Transactional(readOnly = true)
    public Optional<SituacaoAssociado> situacao(long associadoId) {
        return jdbc.sql("select situacao from associado where id = :id")
                .param("id", associadoId)
                .query((rs, n) -> SituacaoAssociado.valueOf(rs.getString(1)))
                .optional();
    }

    /** Desconto do próprio associado (%); vazio quando não informado (vale o parâmetro geral). */
    @Transactional(readOnly = true)
    public Optional<BigDecimal> descontoPercentual(long associadoId) {
        return jdbc.sql("select desconto_percentual from associado where id = :id and desconto_percentual is not null")
                .param("id", associadoId)
                .query(BigDecimal.class)
                .optional();
    }

    /** A primeira cobrança da Em Conta foi emitida: o associado aguardando ativação fica ATIVO. */
    @Transactional
    public void primeiraCobrancaEmitida(long autor, long associadoId) {
        dados.ativarPelaPrimeiraCobranca(autor, associadoId);
    }

    /**
     * Se o associado é de locação: só nesse modelo a mesma UC pode ter várias usinas vigentes ao mesmo tempo. Nos
     * demais (ou sem modelo), uma usina por vez.
     */
    @Transactional(readOnly = true)
    public boolean locacao(long associadoId) {
        return jdbc.sql("select count(*) from associado where id = :id and modelo_comercial = 'LOCACAO'")
                        .param("id", associadoId)
                        .query(Long.class)
                        .single()
                > 0;
    }

    /**
     * Motivo para não vincular uma UC do associado à usina (rateio), ou vazio se pode: benemérito não entra no rateio;
     * usina locada tem um só associado, e o associado de locação só usa usinas exclusivas.
     */
    @Transactional(readOnly = true)
    public Optional<String> impedimentoVinculo(long associadoId, long usinaId) {
        Optional<String> linha = jdbc.sql("select concat(situacao, ':', coalesce(modelo_comercial, '')) from associado"
                        + " where id = :id")
                .param("id", associadoId)
                .query(String.class)
                .optional();
        if (linha.isEmpty()) {
            return Optional.empty();
        }
        String[] partes = linha.get().split(":", -1);
        if (SituacaoAssociado.BENEMERITO.name().equals(partes[0])) {
            return Optional.of("Associado benemérito não entra no rateio: a UC não pode ser vinculada a usina.");
        }
        long outrosLocacao = jdbc.sql("select count(*) from vinculo_uc_usina v join associado a on a.id ="
                        + " v.associado_id where v.fim is null and v.usina_id = :u and v.associado_id <> :a"
                        + " and a.modelo_comercial = 'LOCACAO'")
                .param("u", usinaId)
                .param("a", associadoId)
                .query(Long.class)
                .single();
        if (outrosLocacao > 0) {
            return Optional.of("Usina locada a outro associado: uma usina locada tem um só cliente.");
        }
        if (ModeloComercial.LOCACAO.name().equals(partes[1])) {
            long outros = jdbc.sql("select count(*) from vinculo_uc_usina where fim is null and usina_id = :u"
                            + " and associado_id <> :a")
                    .param("u", usinaId)
                    .param("a", associadoId)
                    .query(Long.class)
                    .single();
            if (outros > 0) {
                return Optional.of(
                        "Associado de locação só usa usinas exclusivas: a usina já tem UC de outro associado.");
            }
        }
        return Optional.empty();
    }
}

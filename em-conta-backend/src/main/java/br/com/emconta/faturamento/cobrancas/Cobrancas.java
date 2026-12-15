package br.com.emconta.faturamento.cobrancas;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Tipos das cobranças Em Conta, compartilhados por emissão, conciliação e consulta. */
public final class Cobrancas {

    private Cobrancas() {}

    /**
     * Situação da cobrança. {@code PROCESSANDO}: enviada (ou a enviar) à Solução 360, sem boleto registrado; só a
     * partir de {@code AGUARDANDO} ela pode ser disponibilizada ao associado. {@code RENEGOCIADA} (título baixado
     * por acordo) não conta como recebida. {@code CANCELADA} libera a UC e competência para nova emissão.
     */
    public enum Situacao {
        PROCESSANDO,
        AGUARDANDO,
        VENCIDA,
        PARCIAL,
        PAGA,
        RENEGOCIADA,
        FALHA,
        CANCELADA;

        /** Em aberto na Solução 360: entra na consulta periódica. */
        boolean acompanhada() {
            return this == PROCESSANDO || this == AGUARDANDO || this == VENCIDA || this == PARCIAL;
        }
    }

    public enum TipoEvento {
        GERADA,
        PAGADOR_VINCULADO,
        TITULO_CRIADO,
        EMISSAO_INCERTA,
        TITULO_RECUPERADO,
        BOLETO_SOLICITADO,
        BOLETO_REGISTRADO,
        REGISTRO_RECUSADO,
        FALHA_EMISSAO,
        S360_INDISPONIVEL,
        NOVA_TENTATIVA,
        VENCIDA,
        PAGAMENTO_PARCIAL,
        PAGA,
        RENEGOCIADA,
        CANCELADA,
        CANCELADA_NA_S360,
        BAIXA_POR_PRESCRICAO,
        BLOQUEADA_NA_S360,
        DESBLOQUEADA_NA_S360,
        VENCIMENTO_ALTERADO,
        DISPONIBILIZADA,
        FATURA_SUBSTITUIDA,
        RECUSA_POR_PAGAMENTO
    }

    /** De onde veio a tarifa usada no cálculo. */
    public enum OrigemTarifa {
        /** Extraída ou conferida na fatura registrada. */
        FATURA,
        /** Informada na geração (fatura sem tarifa). */
        INFORMADA,
        /**
         * Tarifa sem tributos da configuração do simulador, pela classificação da UC (fonte única desde 15/12/2026). A
         * tarifa lida da fatura fica só como referência.
         */
        SIMULADOR
    }

    public record Evento(TipoEvento tipo, String detalhe, Long autorId, Instant ocorridoEm) {}

    /** Valores pagos como a Solução 360 discrimina (nunca deduzidos da diferença entre pago e emitido). */
    public record Pagamento(
            BigDecimal valorPago,
            BigDecimal juros,
            BigDecimal multa,
            BigDecimal desconto,
            BigDecimal acrescimo,
            LocalDate dataBaixa,
            LocalDate dataCompensacao) {}

    public record Cobranca(
            long id,
            String codigo,
            long associadoId,
            long ucId,
            long faturaId,
            YearMonth competencia,
            Situacao situacao,
            String modeloComercial,
            BigDecimal energiaKwh,
            BigDecimal tarifaKwh,
            OrigemTarifa tarifaOrigem,
            BigDecimal descontoPercentual,
            BigDecimal valor,
            LocalDate vencimento,
            String tituloIdExterno,
            String boletoIdExterno,
            String linhaDigitavel,
            String codigoBarras,
            String pixCopiaCola,
            String nossoNumero,
            Integer situacaoTituloS360,
            Integer situacaoBoletoS360,
            Integer statusCnabS360,
            Pagamento pagamento,
            boolean emissaoIncerta,
            boolean bloqueadaS360,
            boolean faturaSubstituida,
            String falhaMotivo,
            String observacao,
            Instant disponibilizadaEm,
            Long disponibilizadaPor,
            Instant consultadaEm,
            Instant criadaEm,
            long criadaPor,
            long versao) {

        /** Boleto registrado: linha digitável recebida. Antes disso nada vai ao associado. */
        public boolean registrada() {
            return linhaDigitavel != null;
        }
    }

    public record Detalhe(Cobranca cobranca, String faturaIdentificador, List<Evento> eventos) {}

    /** Resultado da conferência de aptidão de uma UC e competência (GC e lote). */
    public enum Aptidao {
        APTA,
        /** Pode emitir, com observação (ex.: tarifa repetida da última cobrança da UC). */
        ALERTA,
        IMPEDITIVA,
        /** Já existe cobrança ativa para a UC e competência. */
        EMITIDA
    }

    /** {@code COB-AAMM-NNNN}: competência e id, como os códigos de fatura. */
    static String codigo(long id, YearMonth competencia) {
        return "COB-%02d%02d-%04d".formatted(competencia.getYear() % 100, competencia.getMonthValue(), id);
    }
}

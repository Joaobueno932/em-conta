package br.com.emconta.integracoes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Solução 360 (Devex): pessoas, títulos, boletos híbridos e links Pix. API pública do módulo de integrações; o
 * adaptador é escolhido por {@code emconta.s360.provedor} ({@code FALSO}, o padrão, ou {@code REAL}). Falhas saem
 * como {@link FalhaS360}; leituras repetem uma vez, escritas nunca (uma escrita sem resposta é "incerta" e quem
 * chama precisa conferir antes de tentar de novo).
 *
 * <p>Os códigos de situação são os da Solução 360, sem tradução: {@link SituacaoBoleto}, {@link SituacaoTitulo} e
 * {@link StatusCnab} documentam os valores conhecidos.
 */
public interface PagamentosS360 {

    /** Qual adaptador atende: {@code FALSO} (em memória) ou {@code REAL}. */
    String provedor();

    // ------------------------------------------------------------------ pessoas

    /**
     * Dados do pagador. {@code documento} só com dígitos (CPF com 11, CNPJ com 14). Endereço completo é exigido
     * pela emissão (DP-12); o adaptador não confere.
     */
    record Pagador(
            boolean pessoaJuridica,
            String documento,
            String nome,
            String email,
            String telefone,
            String cep,
            String logradouro,
            String numero,
            String complemento,
            String bairro,
            String cidade,
            String uf) {}

    /** Pessoa já cadastrada com o documento (PJ por CNPJ, PF por CPF). */
    Optional<String> localizarPessoa(Pagador pagador);

    /** Cadastra a pessoa e o endereço; devolve o id da pessoa na Solução 360. */
    String criarPessoa(Pagador pagador);

    // ------------------------------------------------------------------ títulos e boletos

    /**
     * Título avulso. {@code historico} leva o código da cobrança Em Conta: é por ele que uma emissão incerta é
     * reencontrada em {@link #titulosDaPessoa(String)}.
     */
    record NovoTitulo(String pessoaId, LocalDate vencimento, String historico, BigDecimal valor) {}

    /** Devolve o id do título criado. */
    String criarTitulo(NovoTitulo titulo);

    /** Título como a Solução 360 o devolve. {@code boletoId} nulo: boleto ainda não gerado. */
    record Titulo(
            String id,
            Integer situacao,
            String boletoId,
            String historico,
            LocalDate vencimento,
            BigDecimal valor) {}

    Optional<Titulo> titulo(String id);

    List<Titulo> titulosDaPessoa(String pessoaId);

    /** Pede a geração e o registro do boleto do título. O registro é assíncrono: o boleto aparece no título. */
    void solicitarBoleto(String tituloId);

    /** Boleto (híbrido quando {@code codigoPix} vem preenchido). Valores pagos discriminados pela Solução 360. */
    record Boleto(
            String id,
            String linhaDigitavel,
            String codigoBarra,
            String codigoPix,
            String qrCodePix,
            String nossoNumero,
            LocalDate dataVencimento,
            BigDecimal valor,
            Integer situacao,
            Integer statusCnab,
            BigDecimal valorPago,
            LocalDate dataBaixa,
            LocalDate dataCompensacao,
            BigDecimal valorJurosPago,
            BigDecimal valorMultaPago,
            BigDecimal valorDescontoPago,
            BigDecimal valorAcrescimoPago) {}

    Optional<Boleto> boleto(String id);

    byte[] pdfBoleto(String boletoId);

    void cancelarBoleto(String boletoId);

    void cancelarTitulo(String tituloId);

    void alterarVencimento(String tituloId, LocalDate novoVencimento);

    // ------------------------------------------------------------------ links Pix

    record NovoLinkPix(String pessoaId, BigDecimal valor, String descricao, LocalDate validoAte) {}

    record LinkPix(String guid, String pixCopiaCola, String pixTxId, Instant validoAte) {}

    LinkPix criarLinkPix(NovoLinkPix link);

    /** Situação do Pix como a Solução 360 devolve (texto, a confirmar com a Devex). */
    String situacaoPix(String guid);

    // ------------------------------------------------------------------ códigos

    /** SituacaoBoleto da Solução 360. */
    final class SituacaoBoleto {
        public static final int PENDENTE_GERACAO = -1;
        public static final int EM_ABERTO = 0;
        public static final int BAIXADO = 1;
        public static final int CANCELADO = 2;
        public static final int BAIXADO_PARCIAL = 3;

        private SituacaoBoleto() {}
    }

    /** SituacaoTitulo da Solução 360. */
    final class SituacaoTitulo {
        public static final int BLOQUEADO_POR_ACORDO = -2;
        public static final int BLOQUEADO = -1;
        public static final int EM_ABERTO = 0;
        public static final int BAIXADO = 1;
        public static final int CANCELADO = 2;
        public static final int BAIXADO_POR_ACORDO = 3;
        public static final int BAIXADO_PARCIALMENTE = 4;
        public static final int BAIXADO_POR_PRESCRICAO = 102;

        private SituacaoTitulo() {}
    }

    /** StatusCNAB da Solução 360. */
    final class StatusCnab {
        public static final int PENDENTE_GERACAO = -1;
        public static final int NAO_REMETIDO = 0;
        public static final int REGISTRADO = 2;
        public static final int BAIXADO = 4;
        public static final int REGISTRADO_ONLINE = 5;
        public static final int CANCELADO = 6;
        public static final int SOLICITADO_REGISTRO = 7;
        public static final int REGISTRO_RECUSADO = 8;
        public static final int SOLICITADO_CANCELAMENTO = 9;
        public static final int CANCELAMENTO_RECUSADO = 10;

        private StatusCnab() {}
    }
}

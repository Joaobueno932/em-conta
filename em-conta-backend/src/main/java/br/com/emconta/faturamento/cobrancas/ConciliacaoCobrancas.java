package br.com.emconta.faturamento.cobrancas;

import br.com.emconta.associados.PendenciasAssociados;
import br.com.emconta.faturamento.CobrancaPaga;
import br.com.emconta.faturamento.CobrancaVencida;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Cobranca;
import br.com.emconta.faturamento.cobrancas.Cobrancas.Situacao;
import br.com.emconta.faturamento.cobrancas.Cobrancas.TipoEvento;
import br.com.emconta.integracoes.FalhaS360;
import br.com.emconta.integracoes.PagamentosS360;
import br.com.emconta.integracoes.PagamentosS360.Boleto;
import br.com.emconta.integracoes.PagamentosS360.SituacaoBoleto;
import br.com.emconta.integracoes.PagamentosS360.SituacaoTitulo;
import br.com.emconta.integracoes.PagamentosS360.StatusCnab;
import br.com.emconta.integracoes.PagamentosS360.Titulo;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conciliação da cobrança com a Solução 360 (consulta periódica, webhook e pré-checagens). Situação do título e do
 * boleto viram a situação Em Conta (decisão provisória de 07/12/2026):
 *
 * <ul>
 *   <li>título {@code BaixadoPorAcordo} → RENEGOCIADA (não conta como recebida);
 *   <li>título {@code BaixadoPorPrescricao} → CANCELADA, "baixa por prescrição, sem recebimento";
 *   <li>título {@code Bloqueado}/{@code BloqueadoPorAcordo} → mantém a situação, marca "bloqueado na S360" e abre
 *       pendência de revisão;
 *   <li>boleto ou título baixado → PAGA; parcial → PARCIAL; cancelado → CANCELADA; registro recusado → FALHA;
 *   <li>boleto em aberto e registrado → AGUARDANDO, ou VENCIDA depois do vencimento.
 * </ul>
 *
 * Os valores pagos (juros, multa, desconto, acréscimo) são os campos do boleto, nunca a diferença entre pago e
 * emitido.
 */
@Service
public class ConciliacaoCobrancas {

    private final JdbcClient jdbc;
    private final RegistroCobrancas registro;
    private final PagamentosS360 s360;
    private final PendenciasAssociados pendencias;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    ConciliacaoCobrancas(
            JdbcClient jdbc,
            RegistroCobrancas registro,
            PagamentosS360 s360,
            PendenciasAssociados pendencias,
            ApplicationEventPublisher eventos,
            Clock clock) {
        this.jdbc = jdbc;
        this.registro = registro;
        this.s360 = s360;
        this.pendencias = pendencias;
        this.eventos = eventos;
        this.clock = clock;
    }

    /** Lê título e boleto na Solução 360 e aplica o resultado. Leituras fora da transação. */
    public void conciliar(long id) {
        Cobranca atual = registro.exigir(id);
        if (atual.tituloIdExterno() == null) {
            return;
        }
        Titulo titulo = s360.titulo(atual.tituloIdExterno()).orElse(null);
        String boletoId =
                atual.boletoIdExterno() != null ? atual.boletoIdExterno() : titulo == null ? null : titulo.boletoId();
        Boleto boleto = boletoId == null ? null : s360.boleto(boletoId).orElse(null);
        aplicar(id, titulo, boletoId, boleto);
    }

    /** Situação do título e do boleto (já lidos) sobre a cobrança travada. */
    @Transactional
    public void aplicar(long id, Titulo titulo, String boletoId, Boleto boleto) {
        Cobranca c = registro.travar(id).orElseThrow(RegistroCobrancas::naoEncontrada);
        Instant agora = clock.instant();
        Integer sitTitulo = titulo == null ? c.situacaoTituloS360() : titulo.situacao();
        Integer sitBoleto = boleto == null ? c.situacaoBoletoS360() : boleto.situacao();
        Integer cnab = boleto == null ? c.statusCnabS360() : boleto.statusCnab();
        boolean registradoAgora = c.linhaDigitavel() == null && boleto != null && boleto.linhaDigitavel() != null;

        jdbc.sql("update cobranca set boleto_id_externo = coalesce(:boleto, boleto_id_externo),"
                        + " linha_digitavel = coalesce(:linha, linha_digitavel),"
                        + " codigo_barras = coalesce(:barras, codigo_barras),"
                        + " pix_copia_cola = coalesce(:pix, pix_copia_cola),"
                        + " nosso_numero = coalesce(:nosso, nosso_numero), situacao_titulo_s360 = :st,"
                        + " situacao_boleto_s360 = :sb, status_cnab_s360 = :cnab,"
                        + " valor_pago = coalesce(:pago, valor_pago), valor_juros_pago = coalesce(:juros, valor_juros_pago),"
                        + " valor_multa_pago = coalesce(:multa, valor_multa_pago),"
                        + " valor_desconto_pago = coalesce(:desconto, valor_desconto_pago),"
                        + " valor_acrescimo_pago = coalesce(:acrescimo, valor_acrescimo_pago),"
                        + " data_baixa = coalesce(:baixa, data_baixa),"
                        + " data_compensacao = coalesce(:compensacao, data_compensacao), consultada_em = :agora"
                        + " where id = :id")
                .param("boleto", boletoId)
                .param("linha", boleto == null ? null : boleto.linhaDigitavel())
                .param("barras", boleto == null ? null : boleto.codigoBarra())
                .param("pix", boleto == null ? null : boleto.codigoPix())
                .param("nosso", boleto == null ? null : boleto.nossoNumero())
                .param("st", sitTitulo)
                .param("sb", sitBoleto)
                .param("cnab", cnab)
                .param("pago", boleto == null ? null : boleto.valorPago())
                .param("juros", boleto == null ? null : boleto.valorJurosPago())
                .param("multa", boleto == null ? null : boleto.valorMultaPago())
                .param("desconto", boleto == null ? null : boleto.valorDescontoPago())
                .param("acrescimo", boleto == null ? null : boleto.valorAcrescimoPago())
                .param("baixa", boleto == null ? null : boleto.dataBaixa())
                .param("compensacao", boleto == null ? null : boleto.dataCompensacao())
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .update();
        if (registradoAgora) {
            registro.evento(
                    id,
                    TipoEvento.BOLETO_REGISTRADO,
                    boleto.codigoPix() == null ? "Boleto registrado" : "Boleto e Pix registrados",
                    null,
                    agora);
        }

        boolean bloqueado = sitTitulo != null
                && (sitTitulo == SituacaoTitulo.BLOQUEADO || sitTitulo == SituacaoTitulo.BLOQUEADO_POR_ACORDO);
        if (bloqueado != c.bloqueadaS360()) {
            jdbc.sql("update cobranca set bloqueada_s360 = :b, versao = versao + 1 where id = :id")
                    .param("b", bloqueado)
                    .param("id", id)
                    .update();
            registro.evento(
                    id,
                    bloqueado ? TipoEvento.BLOQUEADA_NA_S360 : TipoEvento.DESBLOQUEADA_NA_S360,
                    bloqueado ? "Título bloqueado na Solução 360; situação mantida até a revisão" : null,
                    null,
                    agora);
            if (bloqueado) {
                pendencias.revisarCobranca(
                        c.associadoId(),
                        c.codigo(),
                        "Revisar cobrança " + c.codigo() + ": título bloqueado na Solução 360");
            }
        }
        if (bloqueado || c.situacao() == Situacao.CANCELADA) {
            return; // bloqueado: mantém a situação anterior
        }
        Situacao nova = novaSituacao(
                c, sitTitulo, sitBoleto, cnab, c.registrada() || boleto != null && boleto.linhaDigitavel() != null);
        if (nova == c.situacao()) {
            return;
        }
        String observacao = null;
        TipoEvento tipo;
        String detalhe = null;
        switch (nova) {
            case RENEGOCIADA -> {
                tipo = TipoEvento.RENEGOCIADA;
                detalhe = "Título baixado por acordo na Solução 360; não conta como recebido";
            }
            case CANCELADA -> {
                boolean prescricao = Objects.equals(sitTitulo, SituacaoTitulo.BAIXADO_POR_PRESCRICAO);
                tipo = prescricao ? TipoEvento.BAIXA_POR_PRESCRICAO : TipoEvento.CANCELADA_NA_S360;
                observacao = prescricao ? "baixa por prescrição, sem recebimento" : "cancelada na Solução 360";
                detalhe = observacao;
            }
            case FALHA -> {
                tipo = TipoEvento.REGISTRO_RECUSADO;
                detalhe = "Registro do boleto recusado pelo banco";
            }
            case PAGA -> tipo = TipoEvento.PAGA;
            case PARCIAL -> tipo = TipoEvento.PAGAMENTO_PARCIAL;
            case VENCIDA -> tipo = TipoEvento.VENCIDA;
            default -> tipo = null;
        }
        jdbc.sql("update cobranca set situacao = :s, observacao = coalesce(:o, observacao),"
                        + " falha_motivo = case when :s = 'FALHA' then :d else falha_motivo end,"
                        + " atualizada_em = :agora, versao = versao + 1 where id = :id")
                .param("s", nova.name())
                .param("o", observacao)
                .param("d", detalhe)
                .param("agora", Timestamp.from(agora))
                .param("id", id)
                .update();
        if (tipo != null) {
            registro.evento(id, tipo, detalhe, null, agora);
        }
        if (nova == Situacao.PAGA) {
            eventos.publishEvent(
                    new CobrancaPaga(id, c.codigo(), c.associadoId(), boleto == null ? null : boleto.valorPago()));
        }
        if (nova == Situacao.VENCIDA) {
            int avisada = jdbc.sql("update cobranca set vencida_avisada = true where id = :id and not vencida_avisada")
                    .param("id", id)
                    .update();
            if (avisada > 0) {
                eventos.publishEvent(new CobrancaVencida(id, c.codigo(), c.associadoId(), c.criadaPor()));
            }
        }
    }

    private Situacao novaSituacao(Cobranca c, Integer sitTitulo, Integer sitBoleto, Integer cnab, boolean registrado) {
        if (Objects.equals(sitTitulo, SituacaoTitulo.BAIXADO_POR_ACORDO)) {
            return Situacao.RENEGOCIADA;
        }
        if (Objects.equals(sitTitulo, SituacaoTitulo.BAIXADO_POR_PRESCRICAO)) {
            return Situacao.CANCELADA;
        }
        if (Objects.equals(cnab, StatusCnab.REGISTRO_RECUSADO)) {
            return Situacao.FALHA;
        }
        if (Objects.equals(sitBoleto, SituacaoBoleto.BAIXADO) || Objects.equals(sitTitulo, SituacaoTitulo.BAIXADO)) {
            return Situacao.PAGA;
        }
        if (Objects.equals(sitBoleto, SituacaoBoleto.BAIXADO_PARCIAL)
                || Objects.equals(sitTitulo, SituacaoTitulo.BAIXADO_PARCIALMENTE)) {
            return Situacao.PARCIAL;
        }
        if (Objects.equals(sitBoleto, SituacaoBoleto.CANCELADO)
                || Objects.equals(sitTitulo, SituacaoTitulo.CANCELADO)) {
            return Situacao.CANCELADA;
        }
        if (registrado && Objects.equals(sitBoleto, SituacaoBoleto.EM_ABERTO)) {
            return c.vencimento().isBefore(LocalDate.now(clock)) ? Situacao.VENCIDA : Situacao.AGUARDANDO;
        }
        return c.situacao();
    }

    /** Consulta tolerante (consulta periódica e webhook): indisponibilidade fica para a próxima rodada. */
    public boolean tentarConciliar(long id) {
        try {
            conciliar(id);
            return true;
        } catch (FalhaS360 f) {
            return false;
        }
    }
}

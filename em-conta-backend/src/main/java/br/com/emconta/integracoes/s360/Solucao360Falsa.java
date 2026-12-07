package br.com.emconta.integracoes.s360;

import br.com.emconta.integracoes.FalhaS360;
import br.com.emconta.integracoes.FalhaS360.Tipo;
import br.com.emconta.integracoes.PagamentosS360;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Solução 360 em memória ({@code emconta.s360.provedor = FALSO}, o padrão): nada sai da máquina. O registro do
 * boleto é assíncrono como no real: o boleto nasce {@code PendenteGeracao}/{@code SolicitadoRegistro} e fica
 * registrado (linha digitável e Pix) na consulta seguinte. Os métodos públicos fora da interface simulam o que só a
 * Solução 360 faria (pagamento, bloqueio, recusa, falta de resposta) e servem aos testes e à demonstração.
 */
@Component
@ConditionalOnProperty(name = "emconta.s360.provedor", havingValue = "FALSO", matchIfMissing = true)
public class Solucao360Falsa implements PagamentosS360 {

    private final Clock clock;
    private final AtomicLong sequencia = new AtomicLong(1000);
    private final Map<String, String> pessoas = new ConcurrentHashMap<>();
    private final Map<String, TituloFalso> titulos = new ConcurrentHashMap<>();
    private final Map<String, BoletoFalso> boletos = new ConcurrentHashMap<>();
    private final Map<String, String> pix = new ConcurrentHashMap<>();
    private volatile boolean proximoTituloSemResposta;
    private volatile boolean proximoRegistroRecusado;
    private volatile boolean indisponivel;

    Solucao360Falsa(Clock clock) {
        this.clock = clock;
    }

    private static final class TituloFalso {
        final String id;
        final String pessoaId;
        final String historico;
        final BigDecimal valor;
        LocalDate vencimento;
        int situacao = SituacaoTitulo.EM_ABERTO;
        String boletoId;

        TituloFalso(String id, String pessoaId, String historico, BigDecimal valor, LocalDate vencimento) {
            this.id = id;
            this.pessoaId = pessoaId;
            this.historico = historico;
            this.valor = valor;
            this.vencimento = vencimento;
        }
    }

    private static final class BoletoFalso {
        final String id;
        final String tituloId;
        boolean registrado;
        boolean recusado;
        int situacao = SituacaoBoleto.PENDENTE_GERACAO;
        int statusCnab = StatusCnab.SOLICITADO_REGISTRO;
        BigDecimal valorPago;
        BigDecimal juros;
        BigDecimal multa;
        BigDecimal desconto;
        BigDecimal acrescimo;
        LocalDate dataBaixa;

        BoletoFalso(String id, String tituloId) {
            this.id = id;
            this.tituloId = tituloId;
        }
    }

    @Override
    public String provedor() {
        return "FALSO";
    }

    @Override
    public Optional<String> localizarPessoa(Pagador pagador) {
        conferirDisponivel(true);
        return Optional.ofNullable(pessoas.get(pagador.documento()));
    }

    @Override
    public String criarPessoa(Pagador pagador) {
        conferirDisponivel(false);
        return pessoas.computeIfAbsent(pagador.documento(), d -> "P" + sequencia.incrementAndGet());
    }

    @Override
    public synchronized String criarTitulo(NovoTitulo novo) {
        conferirDisponivel(false);
        String id = String.valueOf(sequencia.incrementAndGet());
        titulos.put(id, new TituloFalso(id, novo.pessoaId(), novo.historico(), novo.valor(), novo.vencimento()));
        if (proximoTituloSemResposta) {
            proximoTituloSemResposta = false;
            // O título foi criado, mas a resposta "se perdeu": emissão incerta para quem chamou.
            throw new FalhaS360(Tipo.INCERTA, "Solução 360 sem resposta", List.of());
        }
        return id;
    }

    @Override
    public Optional<Titulo> titulo(String id) {
        conferirDisponivel(true);
        return Optional.ofNullable(titulos.get(id)).map(Solucao360Falsa::titulo);
    }

    @Override
    public List<Titulo> titulosDaPessoa(String pessoaId) {
        conferirDisponivel(true);
        List<Titulo> lista = new ArrayList<>();
        titulos.values().stream()
                .filter(t -> t.pessoaId.equals(pessoaId))
                .forEach(t -> lista.add(titulo(t)));
        return lista;
    }

    private static Titulo titulo(TituloFalso t) {
        return new Titulo(t.id, t.situacao, t.boletoId, t.historico, t.vencimento, t.valor);
    }

    @Override
    public synchronized void solicitarBoleto(String tituloId) {
        conferirDisponivel(false);
        TituloFalso t = titulos.get(tituloId);
        if (t == null) {
            throw new FalhaS360(Tipo.RECUSADA, "Título não encontrado", List.of("Título " + tituloId + " inexistente"));
        }
        if (t.boletoId != null) {
            throw new FalhaS360(Tipo.RECUSADA, "Título já tem boleto", List.of());
        }
        BoletoFalso b = new BoletoFalso("B" + sequencia.incrementAndGet(), tituloId);
        if (proximoRegistroRecusado) {
            proximoRegistroRecusado = false;
            b.recusado = true;
        }
        boletos.put(b.id, b);
        t.boletoId = b.id;
    }

    @Override
    public synchronized Optional<Boleto> boleto(String id) {
        conferirDisponivel(true);
        BoletoFalso b = boletos.get(id);
        if (b == null) {
            return Optional.empty();
        }
        if (!b.registrado) {
            // Registro assíncrono: conclui na consulta seguinte à solicitação.
            b.registrado = true;
            if (b.recusado) {
                b.statusCnab = StatusCnab.REGISTRO_RECUSADO;
            } else {
                b.situacao = SituacaoBoleto.EM_ABERTO;
                b.statusCnab = StatusCnab.REGISTRADO_ONLINE;
            }
            return Optional.of(boleto(b, false));
        }
        return Optional.of(boleto(b, b.statusCnab != StatusCnab.REGISTRO_RECUSADO));
    }

    private Boleto boleto(BoletoFalso b, boolean comCodigos) {
        TituloFalso t = titulos.get(b.tituloId);
        boolean codigos = comCodigos || b.statusCnab == StatusCnab.REGISTRADO_ONLINE;
        String numero = String.format("%010d", Long.parseLong(b.id.substring(1)));
        return new Boleto(
                b.id,
                codigos ? "00190.00009 0" + numero.substring(0, 4) + "." + numero.substring(4) + " 0 0000" : null,
                codigos ? "0019" + numero : null,
                codigos ? "00020126580014BR.GOV.BCB.PIX0136" + b.id + "5204000053039865802BR" : null,
                null,
                codigos ? numero : null,
                t.vencimento,
                t.valor,
                b.situacao,
                b.statusCnab,
                b.valorPago,
                b.dataBaixa,
                b.dataBaixa,
                b.juros,
                b.multa,
                b.desconto,
                b.acrescimo);
    }

    @Override
    public byte[] pdfBoleto(String boletoId) {
        conferirDisponivel(true);
        if (!boletos.containsKey(boletoId)) {
            throw new FalhaS360(Tipo.RECUSADA, "Boleto não encontrado", List.of());
        }
        return ("%PDF-1.4\n% boleto de demonstração " + boletoId + "\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);
    }

    @Override
    public synchronized void cancelarBoleto(String boletoId) {
        conferirDisponivel(false);
        BoletoFalso b = boletos.get(boletoId);
        if (b != null) {
            b.situacao = SituacaoBoleto.CANCELADO;
            b.statusCnab = StatusCnab.CANCELADO;
        }
    }

    @Override
    public synchronized void cancelarTitulo(String tituloId) {
        conferirDisponivel(false);
        TituloFalso t = titulos.get(tituloId);
        if (t != null) {
            t.situacao = SituacaoTitulo.CANCELADO;
        }
    }

    @Override
    public synchronized void alterarVencimento(String tituloId, LocalDate novoVencimento) {
        conferirDisponivel(false);
        TituloFalso t = titulos.get(tituloId);
        if (t != null) {
            t.vencimento = novoVencimento;
        }
    }

    @Override
    public LinkPix criarLinkPix(NovoLinkPix link) {
        conferirDisponivel(false);
        String guid = UUID.randomUUID().toString();
        pix.put(guid, "PENDENTE");
        return new LinkPix(
                guid,
                "00020126580014BR.GOV.BCB.PIX0136" + guid + "5204000053039865802BR",
                "TX" + sequencia.incrementAndGet(),
                link.validoAte().atTime(23, 59, 59).toInstant(ZoneOffset.UTC));
    }

    @Override
    public String situacaoPix(String guid) {
        conferirDisponivel(true);
        return pix.get(guid);
    }

    private void conferirDisponivel(boolean leitura) {
        if (indisponivel) {
            throw new FalhaS360(
                    leitura ? Tipo.INDISPONIVEL : Tipo.INCERTA, "Solução 360 sem resposta", List.of());
        }
    }

    // ------------------------------------------------------------------ simulação

    /** A próxima criação de título é feita, mas a resposta não chega (emissão incerta). */
    public void proximoTituloSemResposta() {
        proximoTituloSemResposta = true;
    }

    /** O próximo boleto solicitado tem o registro recusado pelo banco. */
    public void proximoRegistroRecusado() {
        proximoRegistroRecusado = true;
    }

    public void indisponivel(boolean valor) {
        indisponivel = valor;
    }

    /** Baixa total do boleto, com juros e multa discriminados (o valor pago inclui os encargos). */
    public synchronized void baixarTotal(String boletoId, BigDecimal juros, BigDecimal multa) {
        BoletoFalso b = boletos.get(boletoId);
        TituloFalso t = titulos.get(b.tituloId);
        b.situacao = SituacaoBoleto.BAIXADO;
        b.statusCnab = StatusCnab.BAIXADO;
        b.juros = juros;
        b.multa = multa;
        b.desconto = BigDecimal.ZERO;
        b.acrescimo = BigDecimal.ZERO;
        b.valorPago = t.valor.add(juros).add(multa);
        b.dataBaixa = LocalDate.now(clock);
        t.situacao = SituacaoTitulo.BAIXADO;
    }

    public synchronized void baixarParcial(String boletoId, BigDecimal valorPago) {
        BoletoFalso b = boletos.get(boletoId);
        b.situacao = SituacaoBoleto.BAIXADO_PARCIAL;
        b.valorPago = valorPago;
        b.dataBaixa = LocalDate.now(clock);
        titulos.get(b.tituloId).situacao = SituacaoTitulo.BAIXADO_PARCIALMENTE;
    }

    /** Muda a situação do título como faria uma ação na própria Solução 360 (acordo, prescrição, bloqueio). */
    public synchronized void situacaoDoTitulo(String tituloId, int situacao) {
        titulos.get(tituloId).situacao = situacao;
    }

    public synchronized void pixPago(String guid) {
        pix.put(guid, "PAGO");
    }

    /** Esquece tudo (testes). */
    public synchronized void reiniciar() {
        pessoas.clear();
        titulos.clear();
        boletos.clear();
        pix.clear();
        proximoTituloSemResposta = false;
        proximoRegistroRecusado = false;
        indisponivel = false;
    }
}

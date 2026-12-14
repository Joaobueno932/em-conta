package br.com.emconta.faturamento.inadimplencia;

import br.com.emconta.associados.ClienteAssociados;
import br.com.emconta.documentos.GeracaoDocumentos;
import br.com.emconta.faturamento.faturas.FalhaFaturas;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Canal;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Cartao;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Resultado;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.Situacao;
import br.com.emconta.faturamento.inadimplencia.Inadimplencia.TipoContato;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * E-mail de cobrança e de aviso a partir de um caso de inadimplência, com o texto de um modelo "Aviso de
 * inadimplência" de Documentos (versão disponível). Só fica disponível com SMTP real: há um {@link JavaMailSender}
 * configurado e o ambiente declarou {@code emconta.inadimplencia.email.habilitado=true} (desligado por padrão, também
 * com o Mailpit local). O envio registra um contato no caso (canal e-mail). Endereços e textos não vão para o log.
 */
@Service
public class EmailInadimplencia {

    private static final Logger log = LoggerFactory.getLogger(EmailInadimplencia.class);
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record Configuracao(boolean disponivel, List<GeracaoDocumentos.Modelo> modelos) {}

    public record Previa(GeracaoDocumentos.Modelo modelo, String assunto, String corpo, List<String> destinatarios) {}

    private final Inadimplencia inadimplencia;
    private final GeracaoDocumentos documentos;
    private final ClienteAssociados associados;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String remetente;
    // Não final: os testes ligam o envio sem criar outro contexto (ReflectionTestUtils).
    private boolean habilitado;

    EmailInadimplencia(
            Inadimplencia inadimplencia,
            GeracaoDocumentos documentos,
            ClienteAssociados associados,
            ObjectProvider<JavaMailSender> mailSender,
            @Value("${emconta.acesso.email.remetente}") String remetente,
            @Value("${emconta.inadimplencia.email.habilitado:false}") boolean habilitado) {
        this.inadimplencia = inadimplencia;
        this.documentos = documentos;
        this.associados = associados;
        this.mailSender = mailSender;
        this.remetente = remetente;
        this.habilitado = habilitado;
    }

    /** SMTP real: sender configurado e o ambiente habilitou o envio. */
    public boolean disponivel() {
        return habilitado && mailSender.getIfAvailable() != null;
    }

    public Configuracao configuracao() {
        return new Configuracao(
                disponivel(),
                disponivel() ? documentos.disponiveis(GeracaoDocumentos.Tipo.AVISO_INADIMPLENCIA) : List.of());
    }

    /** Assunto e corpo preenchidos com o caso, e os e-mails dos contatos ativos do associado. */
    public Previa previa(long casoId, long modeloId) {
        exigirDisponivel();
        Cartao c = inadimplencia.detalhe(casoId).cartao();
        GeracaoDocumentos.Modelo modelo = modeloDeAviso(modeloId);
        GeracaoDocumentos.Texto t = documentos.texto(modelo.id(), valores(c), ucs(c));
        return new Previa(t.modelo(), t.assunto(), t.corpo(), destinatarios(c.associadoId()));
    }

    /**
     * Envia o e-mail ao destinatário (um dos contatos do associado) e registra o contato no caso. Falha do SMTP: nada
     * é registrado.
     */
    public void enviar(long autor, long casoId, long modeloId, String destinatario) {
        Previa p = previa(casoId, modeloId);
        Cartao c = inadimplencia.detalhe(casoId).cartao();
        if (c.situacao() != Situacao.ABERTO) {
            throw FalhaFaturas.conflito("CASO_REGULARIZADO", "Este caso já foi regularizado.", null);
        }
        // O tipo do contato é o aviso da régua informado no modelo.
        if (p.modelo().tipoAviso() == null) {
            throw FalhaFaturas.camposInvalidos(
                    Map.of("modeloId", "Informe em Documentos qual aviso da régua este modelo é antes de enviar."));
        }
        TipoContato tipo = TipoContato.valueOf(p.modelo().tipoAviso());
        if (destinatario == null || !p.destinatarios().contains(destinatario.strip())) {
            throw FalhaFaturas.camposInvalidos(Map.of("destinatario", "Escolha um e-mail dos contatos do associado."));
        }
        SimpleMailMessage mensagem = new SimpleMailMessage();
        mensagem.setFrom(remetente);
        mensagem.setTo(destinatario.strip());
        mensagem.setSubject(p.assunto());
        mensagem.setText(p.corpo());
        try {
            Objects.requireNonNull(mailSender.getIfAvailable()).send(mensagem);
        } catch (MailException e) {
            // Só o tipo do erro: a mensagem do servidor pode conter o destinatário.
            log.warn("Falha ao enviar e-mail de inadimplência: {}", e.getClass().getSimpleName());
            throw FalhaFaturas.de(
                    HttpStatus.BAD_GATEWAY,
                    "EMAIL_NAO_ENVIADO",
                    "O e-mail não foi enviado (falha no servidor de e-mail). Nada foi registrado no caso.",
                    null);
        }
        inadimplencia.registrarContato(
                autor,
                casoId,
                new Inadimplencia.Contato(
                        null,
                        Canal.EMAIL,
                        tipo,
                        Resultado.AVISO_ENVIADO,
                        null,
                        null,
                        "E-mail enviado: " + p.modelo().nome() + " (versão "
                                + p.modelo().versao() + ")"));
    }

    private void exigirDisponivel() {
        if (!disponivel()) {
            throw FalhaFaturas.conflito(
                    "EMAIL_INDISPONIVEL", "O envio de e-mail não está configurado neste ambiente.", null);
        }
    }

    private GeracaoDocumentos.Modelo modeloDeAviso(long modeloId) {
        return documentos
                .disponivel(modeloId)
                .filter(m -> m.tipo() == GeracaoDocumentos.Tipo.AVISO_INADIMPLENCIA)
                .orElseThrow(() -> FalhaFaturas.camposInvalidos(
                        Map.of("modeloId", "Escolha um modelo de aviso de inadimplência com versão disponível.")));
    }

    private List<String> destinatarios(long associadoId) {
        LinkedHashSet<String> emails = new LinkedHashSet<>();
        associados.contatos(associadoId).forEach(k -> {
            if (k.email() != null && !k.email().isBlank()) {
                emails.add(k.email().strip());
            }
        });
        return List.copyOf(emails);
    }

    static Map<String, String> valores(Cartao c) {
        NumberFormat moeda = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"));
        Map<String, String> v = new HashMap<>();
        v.put("nome", c.associadoNome());
        v.put("total_vencido", moeda.format(c.totalVencido()).replace(' ', ' '));
        v.put("vencimento_mais_antigo", DATA.format(c.vencimentoReferencia()));
        v.put("dias_atraso", String.valueOf(c.dias()));
        v.put("cobrancas_vencidas", String.valueOf(c.quantidadeCobrancas()));
        return v;
    }

    private static List<Map<String, String>> ucs(Cartao c) {
        return c.ucs().stream().map(n -> Map.of("uc_numero", n)).toList();
    }
}

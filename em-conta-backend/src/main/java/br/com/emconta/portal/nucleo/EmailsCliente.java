package br.com.emconta.portal.nucleo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Códigos e convites da API do cliente por e-mail, em texto simples, pelo SMTP da aplicação. Endereços, códigos
 * e links nunca vão para o log; em falha, só o tipo do erro.
 */
@Component
class EmailsCliente implements EnvioCodigoCliente {

    private static final Logger log = LoggerFactory.getLogger(EmailsCliente.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String remetente;

    EmailsCliente(
            ObjectProvider<JavaMailSender> mailSender,
            @Value("${emconta.acesso.email.remetente:Em Conta <nao-responda@localhost>}") String remetente) {
        this.mailSender = mailSender;
        this.remetente = remetente;
    }

    @Override
    public boolean atende(Meio meio) {
        return meio == Meio.EMAIL;
    }

    @Override
    public boolean enviarCodigo(Meio meio, String destino, String nome, String codigo, String finalidade) {
        if (meio != Meio.EMAIL) {
            return false;
        }
        String texto = """
                Olá%s.

                Seu código para %s no Em Conta é:

                %s

                Ele vale por poucos minutos e só pode ser usado uma vez. Não o compartilhe com ninguém:
                a equipe do Em Conta nunca pede este código.

                Se você não fez este pedido, ignore esta mensagem.

                Em Conta
                """.formatted(nome == null || nome.isBlank() ? "" : ", " + nome, finalidade, codigo);
        return enviar("código", destino, "Em Conta: seu código de acesso", texto);
    }

    @Override
    public boolean enviarConvite(String email, String nome, String associado, String link) {
        String texto = """
                Olá, %s.

                Você foi convidado(a) para acompanhar %s no Em Conta: faturas, cobranças, contratos e chamados.

                Para criar seu acesso, abra o link abaixo:
                %s

                O link é pessoal e pode ser usado uma única vez. Se você não esperava este convite, ignore esta
                mensagem.

                Em Conta
                """.formatted(nome, associado, link);
        return enviar("convite do cliente", email, "Em Conta: convite de acesso", texto);
    }

    private boolean enviar(String tipo, String destinatario, String assunto, String texto) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            log.error("E-mail de {} não enviado: SMTP não configurado (spring.mail.host)", tipo);
            return false;
        }
        SimpleMailMessage mensagem = new SimpleMailMessage();
        mensagem.setFrom(remetente);
        mensagem.setTo(destinatario);
        mensagem.setSubject(assunto);
        mensagem.setText(texto);
        try {
            sender.send(mensagem);
            return true;
        } catch (MailException e) {
            log.warn("Falha ao enviar e-mail de {}: {}", tipo, e.getClass().getSimpleName());
            return false;
        }
    }
}

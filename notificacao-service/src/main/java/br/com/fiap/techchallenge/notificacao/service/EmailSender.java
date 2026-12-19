package br.com.fiap.techchallenge.notificacao.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Envia e-mails em texto simples por SMTP. Em desenvolvimento o SMTP é o MailHog,
 * que guarda as mensagens e as mostra em http://localhost:8025 em vez de entregá-las de verdade.
 */
@Component
public class EmailSender {

    private final JavaMailSender mailSender;
    private final String remetente;

    public EmailSender(JavaMailSender mailSender, @Value("${notificacao.email.remetente}") String remetente) {
        this.mailSender = mailSender;
        this.remetente = remetente;
    }

    /** Lança {@link org.springframework.mail.MailException} se o servidor SMTP não aceitar a mensagem. */
    public void enviar(String destinatario, String assunto, String texto) {
        SimpleMailMessage email = new SimpleMailMessage();
        email.setFrom(remetente);
        email.setTo(destinatario);
        email.setSubject(assunto);
        email.setText(texto);
        mailSender.send(email);
    }
}

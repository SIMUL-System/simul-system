package com.simulsystem.backend.business.notificacao.email;

import com.simulsystem.backend.core.exception.EnvioEmailException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Envio por SMTP (Gmail, Mailtrap, Mailpit etc.), configurado pelas
 * variáveis SMTP_*. O plano gratuito da Render bloqueia as portas SMTP;
 * localmente, no docker-compose e num plano pago o envio funciona.
 */
@Component
public class SmtpEmailGateway implements EmailGateway {

    private final JavaMailSender mailSender;
    private final String remetente;

    public SmtpEmailGateway(JavaMailSender mailSender, @Value("${simul.mail.remetente}") String remetente) {
        this.mailSender = mailSender;
        this.remetente = remetente;
    }

    /** Envia por SMTP; falha vira EnvioEmailException. */
    @Override
    public void enviar(String destinatario, String assunto, String texto) {
        SimpleMailMessage email = new SimpleMailMessage();

        email.setFrom(remetente);
        email.setTo(destinatario);
        email.setSubject(assunto);
        email.setText(texto);

        try {
            mailSender.send(email);
        } catch (MailException exception) {
            throw new EnvioEmailException("Não foi possível enviar o e-mail por SMTP.", exception);
        }
    }
}

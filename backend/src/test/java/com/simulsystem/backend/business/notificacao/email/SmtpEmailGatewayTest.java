package com.simulsystem.backend.business.notificacao.email;

import com.simulsystem.backend.core.exception.EnvioEmailException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SmtpEmailGatewayTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final SmtpEmailGateway gateway = new SmtpEmailGateway(mailSender, "simul.sistema@gmail.com");

    @Test
    void deveMontarAMensagemComRemetenteDestinatarioAssuntoETexto() {
        gateway.enviar("morador@exemplo.com", "SIMUL - Lembrete de coleta", "Amanhã tem coleta.");

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());

        SimpleMailMessage enviada = captor.getValue();
        assertThat(enviada.getFrom()).isEqualTo("simul.sistema@gmail.com");
        assertThat(enviada.getTo()).containsExactly("morador@exemplo.com");
        assertThat(enviada.getSubject()).isEqualTo("SIMUL - Lembrete de coleta");
        assertThat(enviada.getText()).isEqualTo("Amanhã tem coleta.");
    }

    @Test
    void deveTransformarFalhaDoServidorSmtpEmEnvioEmailException() {
        // É o que acontece, por exemplo, com a porta SMTP bloqueada na Render gratuita.
        doThrow(new MailSendException("Connection timed out")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> gateway.enviar("morador@exemplo.com", "Assunto", "Texto"))
                .isInstanceOf(EnvioEmailException.class)
                .hasMessageContaining("SMTP")
                .hasCauseInstanceOf(MailSendException.class);
    }
}

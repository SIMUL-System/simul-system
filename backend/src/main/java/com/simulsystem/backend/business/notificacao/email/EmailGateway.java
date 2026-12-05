package com.simulsystem.backend.business.notificacao.email;

/**
 * Transporte do e-mail. Quem envia (lembrete, verificação, recuperação
 * de senha) depende só desta interface; a implementação é o
 * SmtpEmailGateway. Nos testes de sistema ela é substituída por um dublê,
 * para nenhum e-mail sair de verdade.
 */
public interface EmailGateway {

    /**
     * @throws com.simulsystem.backend.core.exception.EnvioEmailException
     *         quando o servidor SMTP recusa ou não responde.
     */
    void enviar(String destinatario, String assunto, String texto);
}

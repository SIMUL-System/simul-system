package com.simulsystem.backend.business.notificacao.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Avisa no log quando o envio automático de lembretes está desligado.
 * Sem NOTIFICACAO_SCHEDULER_ENABLED=true nenhum lembrete sai, e nada mais
 * na aplicação indicaria isso.
 */
@Component
@ConditionalOnProperty(
        prefix = "simul.notificacao.scheduler",
        name = "enabled",
        havingValue = "false",
        matchIfMissing = true
)
public class AvisoAgendadorDesligado {

    private static final Logger LOGGER = LoggerFactory.getLogger(AvisoAgendadorDesligado.class);

    @EventListener(ApplicationReadyEvent.class)
    public void avisar() {
        LOGGER.warn("O envio automático de lembretes está DESLIGADO. "
                + "Defina NOTIFICACAO_SCHEDULER_ENABLED=true para que os lembretes sejam enviados.");
    }
}

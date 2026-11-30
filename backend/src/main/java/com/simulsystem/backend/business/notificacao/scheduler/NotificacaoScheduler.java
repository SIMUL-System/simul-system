package com.simulsystem.backend.business.notificacao.scheduler;

import com.simulsystem.backend.business.notificacao.service.CicloNotificacaoService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** Dispara o ciclo de lembretes a cada minuto (ligado por NOTIFICACAO_SCHEDULER_ENABLED). */
@Component
@ConditionalOnProperty(
        prefix = "simul.notificacao.scheduler",
        name = "enabled",
        havingValue = "true"
)
public class NotificacaoScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotificacaoScheduler.class);

    private final CicloNotificacaoService cicloNotificacaoService;
    private final Clock clock;

    public NotificacaoScheduler(CicloNotificacaoService cicloNotificacaoService, Clock clock) {
        this.cicloNotificacaoService = cicloNotificacaoService;
        this.clock = clock;
    }

    /**
     * Roda um ciclo com o minuto atual (sem segundos) como referência.
     * O Spring usa uma única thread: se um ciclo passar de um minuto, os minutos
     * seguintes são pulados. A janela de recuperação da DecisaoNotificacaoService
     * cobre esse atraso.
     */
    @Scheduled(cron = "${simul.notificacao.scheduler.cron}", zone = "${simul.time-zone}")
    public void executar() {
        LocalDateTime referencia = LocalDateTime.now(clock)
                .truncatedTo(ChronoUnit.MINUTES);

        LOGGER.debug("Iniciando ciclo de notificações. referencia={}", referencia);

        cicloNotificacaoService.executar(referencia);
    }
}

package com.simulsystem.backend.business.notificacao.scheduler;

import com.simulsystem.backend.business.notificacao.service.CicloNotificacaoService;
import com.simulsystem.backend.core.observabilidade.CorrelacaoRequisicaoFilter;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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

    /** Tempo de cada ciclo (métrica simul.lembretes.ciclo: quantidade, total e máximo). */
    public static final String METRICA_CICLO = "simul.lembretes.ciclo";

    private static final DateTimeFormatter ID_CICLO = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    private final CicloNotificacaoService cicloNotificacaoService;
    private final Clock clock;
    private final Timer tempoDoCiclo;

    public NotificacaoScheduler(
            CicloNotificacaoService cicloNotificacaoService,
            Clock clock,
            MeterRegistry meterRegistry
    ) {
        this.cicloNotificacaoService = cicloNotificacaoService;
        this.clock = clock;
        this.tempoDoCiclo = Timer.builder(METRICA_CICLO)
                .description("Tempo de cada ciclo do agendador de lembretes")
                .register(meterRegistry);
    }

    /**
     * Roda um ciclo com o minuto atual (sem segundos) como referência.
     * O Spring usa uma única thread: se um ciclo passar de um minuto, os minutos
     * seguintes são pulados. A janela de recuperação da DecisaoNotificacaoService
     * cobre esse atraso.
     *
     * Os logs do ciclo levam o ID "ciclo-AAAAMMDD-HHMM", como as requisições HTTP
     * levam o X-Request-Id.
     */
    @Scheduled(cron = "${simul.notificacao.scheduler.cron}", zone = "${simul.time-zone}")
    public void executar() {
        LocalDateTime referencia = LocalDateTime.now(clock)
                .truncatedTo(ChronoUnit.MINUTES);

        MDC.put(CorrelacaoRequisicaoFilter.CHAVE_MDC, "ciclo-" + referencia.format(ID_CICLO));

        try {
            LOGGER.debug("Iniciando ciclo de notificações. referencia={}", referencia);

            tempoDoCiclo.record(() -> cicloNotificacaoService.executar(referencia));
        } finally {
            MDC.remove(CorrelacaoRequisicaoFilter.CHAVE_MDC);
        }
    }
}

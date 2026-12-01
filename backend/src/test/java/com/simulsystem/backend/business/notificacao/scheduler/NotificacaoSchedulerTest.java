package com.simulsystem.backend.business.notificacao.scheduler;

import com.simulsystem.backend.business.notificacao.service.CicloNotificacaoService;
import com.simulsystem.backend.core.observabilidade.CorrelacaoRequisicaoFilter;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class NotificacaoSchedulerTest {

    private final ZoneId zoneId = ZoneId.of("America/Sao_Paulo");
    private final Clock clock = Clock.fixed(Instant.parse("2026-08-17T19:00:37Z"), zoneId);

    @Test
    void deveExecutarCicloComHorarioAtualTruncadoParaMinuto() {
        CicloNotificacaoService cicloNotificacaoService = mock(CicloNotificacaoService.class);

        NotificacaoScheduler scheduler =
                new NotificacaoScheduler(cicloNotificacaoService, clock, new SimpleMeterRegistry());

        scheduler.executar();

        verify(cicloNotificacaoService)
                .executar(LocalDateTime.of(2026, 8, 17, 16, 0));
    }

    @Test
    void deveMedirOTempoDeCadaCiclo() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        NotificacaoScheduler scheduler =
                new NotificacaoScheduler(mock(CicloNotificacaoService.class), clock, registry);

        scheduler.executar();
        scheduler.executar();

        assertThat(registry.get(NotificacaoScheduler.METRICA_CICLO).timer().count()).isEqualTo(2);
    }

    @Test
    void deveIdentificarOCicloNosLogsELimparDepois() {
        CicloNotificacaoService cicloNotificacaoService = mock(CicloNotificacaoService.class);
        AtomicReference<String> idDuranteOCiclo = new AtomicReference<>();

        doAnswer(invocacao -> {
            idDuranteOCiclo.set(MDC.get(CorrelacaoRequisicaoFilter.CHAVE_MDC));
            return null;
        }).when(cicloNotificacaoService).executar(any());

        new NotificacaoScheduler(cicloNotificacaoService, clock, new SimpleMeterRegistry()).executar();

        assertThat(idDuranteOCiclo.get()).isEqualTo("ciclo-20260817-1600");
        assertThat(MDC.get(CorrelacaoRequisicaoFilter.CHAVE_MDC)).isNull();
    }

    @Test
    void deveLimparOIdMesmoQuandoOCicloFalha() {
        CicloNotificacaoService cicloNotificacaoService = mock(CicloNotificacaoService.class);
        doThrow(new IllegalStateException("falha simulada")).when(cicloNotificacaoService).executar(any());

        NotificacaoScheduler scheduler =
                new NotificacaoScheduler(cicloNotificacaoService, clock, new SimpleMeterRegistry());

        assertThatThrownBy(scheduler::executar).isInstanceOf(IllegalStateException.class);
        assertThat(MDC.get(CorrelacaoRequisicaoFilter.CHAVE_MDC)).isNull();
    }
}

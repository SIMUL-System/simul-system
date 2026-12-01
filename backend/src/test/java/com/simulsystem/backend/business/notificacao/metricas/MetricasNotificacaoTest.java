package com.simulsystem.backend.business.notificacao.metricas;

import com.simulsystem.backend.business.notificacao.model.StatusNotificacao;
import com.simulsystem.backend.business.notificacao.repository.HistoricoNotificacaoRepository;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MetricasNotificacaoTest {

    @Test
    void deveExporUmaMedidaPorSituacaoComOValorDoBanco() {
        HistoricoNotificacaoRepository repository = mock(HistoricoNotificacaoRepository.class);
        when(repository.countByStatus(StatusNotificacao.ENVIADO)).thenReturn(42L);
        when(repository.countByStatus(StatusNotificacao.FALHA)).thenReturn(3L);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new MetricasNotificacao(registry, repository);

        assertThat(registry.get(MetricasNotificacao.LEMBRETES).gauges())
                .hasSize(StatusNotificacao.values().length);
        assertThat(valor(registry, "ENVIADO")).isEqualTo(42.0);
        assertThat(valor(registry, "FALHA")).isEqualTo(3.0);
        assertThat(valor(registry, "PENDENTE")).isZero();
    }

    @Test
    void deveLerOBancoDeNovoACadaLeituraDaMetrica() {
        HistoricoNotificacaoRepository repository = mock(HistoricoNotificacaoRepository.class);
        when(repository.countByStatus(StatusNotificacao.ENVIADO)).thenReturn(1L, 2L);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new MetricasNotificacao(registry, repository);

        assertThat(valor(registry, "ENVIADO")).isEqualTo(1.0);
        assertThat(valor(registry, "ENVIADO")).isEqualTo(2.0);
    }

    private static double valor(SimpleMeterRegistry registry, String situacao) {
        return registry.get(MetricasNotificacao.LEMBRETES).tag("situacao", situacao).gauge().value();
    }
}

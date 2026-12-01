package com.simulsystem.backend.business.notificacao.metricas;

import com.simulsystem.backend.business.notificacao.model.StatusNotificacao;
import com.simulsystem.backend.business.notificacao.repository.HistoricoNotificacaoRepository;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.stereotype.Component;

/**
 * Métricas dos lembretes, lidas do próprio histórico no banco.
 *
 * simul.lembretes{situacao=ENVIADO|FALHA|PENDENTE|CANCELADO}: quantidade de
 * lembretes em cada situação. Como o valor vem do banco, ele continua certo
 * depois de um reinício ou deploy (um contador em memória voltaria a zero).
 * A consulta só roda quando alguém lê a métrica (GET /actuator/metrics/...,
 * restrito ao ADMIN).
 *
 * O tempo de cada ciclo do agendador é medido no NotificacaoScheduler
 * (simul.lembretes.ciclo).
 */
@Component
public class MetricasNotificacao {

    public static final String LEMBRETES = "simul.lembretes";

    public MetricasNotificacao(MeterRegistry registry, HistoricoNotificacaoRepository repository) {
        for (StatusNotificacao status : StatusNotificacao.values()) {
            Gauge.builder(LEMBRETES, repository, r -> r.countByStatus(status))
                    .tag("situacao", status.name())
                    .description("Lembretes no histórico, por situação")
                    .baseUnit("lembretes")
                    .register(registry);
        }
    }
}

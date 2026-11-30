package com.simulsystem.backend.business.notificacao.service;

import com.simulsystem.backend.business.cronograma.service.CronogramaService;
import com.simulsystem.backend.business.notificacao.model.PreferenciaNotificacao;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

/** Implementação de DecisaoNotificacaoService. */
@Service
public class DecisaoNotificacaoServiceImpl implements DecisaoNotificacaoService {

    private final CronogramaService cronogramaService;
    private final CalculoNotificacaoService calculoNotificacaoService;
    private final int janelaRecuperacaoMinutos;

    public DecisaoNotificacaoServiceImpl(
            CronogramaService cronogramaService,
            CalculoNotificacaoService calculoNotificacaoService,
            @Value("${simul.notificacao.janela-recuperacao-minutos:15}") int janelaRecuperacaoMinutos
    ) {
        if (janelaRecuperacaoMinutos < 1) {
            throw new IllegalArgumentException(
                    "A janela de recuperação dos lembretes deve ser de pelo menos 1 minuto.");
        }

        this.cronogramaService = cronogramaService;
        this.calculoNotificacaoService = calculoNotificacaoService;
        this.janelaRecuperacaoMinutos = janelaRecuperacaoMinutos;
    }

    /**
     * O lembrete vence quando existe uma coleta ativa que começa até
     * (referência + antecedência) e depois de (referência + antecedência − janela).
     *
     * <p>Por que uma janela e não o minuto exato: o agendador roda uma vez por
     * minuto, numa única thread. Se um ciclo demorar mais de um minuto (envio de
     * e-mail lento), se a aplicação reiniciar ou houver deploy, alguns minutos não
     * são processados. Com a janela (15 minutos por padrão), o próximo ciclo ainda
     * encontra a coleta e envia o lembrete com um pequeno atraso, em vez de perdê-lo.
     * O histórico de notificações (restrição única por usuário, rota, coleta e canal)
     * garante que a mesma coleta não gere dois lembretes.
     *
     * <p>Partir da referência para a frente evita o erro de calcular a
     * "próxima coleta a partir de agora": quando a antecedência é maior
     * ou igual ao intervalo entre duas coletas da rota, a próxima coleta
     * não é a coleta cujo lembrete está vencendo.
     */
    @Override
    public Optional<LocalDateTime> buscarColetaParaLembrete(
            PreferenciaNotificacao preferencia,
            LocalDateTime referencia
    ) {
        if (preferencia == null) {
            throw new IllegalArgumentException("A preferência de notificação é obrigatória.");
        }

        if (preferencia.getRota() == null) {
            throw new IllegalArgumentException("A rota da preferência é obrigatória.");
        }

        if (referencia == null) {
            throw new IllegalArgumentException("A data e hora de referência são obrigatórias.");
        }

        LocalDateTime fimDaJanela = calculoNotificacaoService.calcularHorarioColetaAlvo(
                referencia,
                preferencia.getAntecedenciaHoras()
        );

        LocalDateTime inicioDaJanela = fimDaJanela.minusMinutes(janelaRecuperacaoMinutos);

        return cronogramaService.buscarColetaNoIntervalo(preferencia.getRota().getId(), inicioDaJanela, fimDaJanela);
    }
}

package com.simulsystem.backend.business.notificacao.service;

import com.simulsystem.backend.business.notificacao.model.PreferenciaNotificacao;

import java.time.LocalDateTime;
import java.util.Optional;

/** Decide se o lembrete de uma preferência vence no minuto de referência. */
public interface DecisaoNotificacaoService {

    /**
     * Retorna a data/hora da coleta cujo lembrete deve ser enviado no
     * minuto de referência, ou vazio se nenhum lembrete vence agora.
     * Inclui os lembretes que venceram nos últimos minutos (janela de
     * recuperação), para não perder um minuto que o agendador pulou.
     */
    Optional<LocalDateTime> buscarColetaParaLembrete(PreferenciaNotificacao preferencia, LocalDateTime referencia);
}

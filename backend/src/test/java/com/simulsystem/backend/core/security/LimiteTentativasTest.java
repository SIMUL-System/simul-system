package com.simulsystem.backend.core.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Contagem de tentativas por chave dentro de uma janela de tempo. */
class LimiteTentativasTest {

    private static final Duration JANELA = Duration.ofMinutes(15);

    /** Relógio que o teste consegue avançar. */
    private static final class RelogioAjustavel extends Clock {
        private Instant agora = Instant.parse("2026-11-30T12:00:00Z");

        void avancar(Duration tempo) {
            agora = agora.plus(tempo);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    private final RelogioAjustavel relogio = new RelogioAjustavel();
    private final LimiteTentativas limite = new LimiteTentativas(relogio);

    @Test
    void deveBloquearAoAtingirOMaximo() {
        for (int i = 0; i < 4; i++) {
            limite.registrar("login:x", JANELA);
        }
        assertFalse(limite.bloqueado("login:x", 5, JANELA));

        limite.registrar("login:x", JANELA);
        assertTrue(limite.bloqueado("login:x", 5, JANELA));
    }

    @Test
    void deveLiberarDepoisQueAJanelaPassa() {
        for (int i = 0; i < 5; i++) {
            limite.registrar("login:x", JANELA);
        }

        relogio.avancar(JANELA.plusSeconds(1));

        assertFalse(limite.bloqueado("login:x", 5, JANELA));
    }

    @Test
    void permitirNaoContaATentativaRecusada() {
        assertTrue(limite.permitir("envio:x", 2, JANELA));
        assertTrue(limite.permitir("envio:x", 2, JANELA));
        assertFalse(limite.permitir("envio:x", 2, JANELA));

        relogio.avancar(JANELA.plusSeconds(1));

        assertTrue(limite.permitir("envio:x", 2, JANELA));
    }

    @Test
    void chavesDiferentesNaoSeMisturamELimparZera() {
        for (int i = 0; i < 5; i++) {
            limite.registrar("login:a", JANELA);
        }

        assertFalse(limite.bloqueado("login:b", 5, JANELA));

        limite.limpar("login:a");
        assertFalse(limite.bloqueado("login:a", 5, JANELA));
    }
}

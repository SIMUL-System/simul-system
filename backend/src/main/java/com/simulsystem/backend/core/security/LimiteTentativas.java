package com.simulsystem.backend.core.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conta tentativas recentes por chave (por exemplo, "login:" + índice do e-mail)
 * para frear força bruta de senha e envio repetido de e-mails.
 *
 * <p>Fica na memória do servidor: reiniciar a aplicação zera as contagens, o que
 * é aceitável para uma instância única. A chave usa o índice HMAC do e-mail, e
 * não o e-mail, para não guardar dado pessoal em claro nem na memória.
 */
@Component
public class LimiteTentativas {

    /** Acima disso, as chaves sem tentativa recente são descartadas. */
    private static final int LIMITE_DE_CHAVES = 10_000;

    private final Map<String, Deque<Instant>> tentativas = new ConcurrentHashMap<>();
    private final Clock clock;

    public LimiteTentativas(Clock clock) {
        this.clock = clock;
    }

    /** A chave já atingiu o máximo de tentativas dentro da janela? (Não registra nada.) */
    public boolean bloqueado(String chave, int maximo, Duration janela) {
        Deque<Instant> fila = tentativas.get(chave);

        if (fila == null) {
            return false;
        }

        synchronized (fila) {
            descartarAntigas(fila, janela);
            return fila.size() >= maximo;
        }
    }

    /** Registra uma tentativa (por exemplo, uma senha errada). */
    public void registrar(String chave, Duration janela) {
        limparSeCheio(janela);

        Deque<Instant> fila = tentativas.computeIfAbsent(chave, ignorada -> new ArrayDeque<>());

        synchronized (fila) {
            descartarAntigas(fila, janela);
            fila.addLast(clock.instant());
        }
    }

    /**
     * Registra a tentativa só se ainda houver espaço na janela.
     * Devolve false quando o limite já foi atingido (a tentativa não conta).
     */
    public boolean permitir(String chave, int maximo, Duration janela) {
        limparSeCheio(janela);

        Deque<Instant> fila = tentativas.computeIfAbsent(chave, ignorada -> new ArrayDeque<>());

        synchronized (fila) {
            descartarAntigas(fila, janela);

            if (fila.size() >= maximo) {
                return false;
            }

            fila.addLast(clock.instant());
            return true;
        }
    }

    /** Zera a contagem da chave (por exemplo, depois de um login certo). */
    public void limpar(String chave) {
        tentativas.remove(chave);
    }

    private void descartarAntigas(Deque<Instant> fila, Duration janela) {
        Instant limite = clock.instant().minus(janela);

        while (!fila.isEmpty() && !fila.peekFirst().isAfter(limite)) {
            fila.pollFirst();
        }
    }

    /** Evita que o mapa cresça sem fim com chaves antigas. */
    private void limparSeCheio(Duration janela) {
        if (tentativas.size() < LIMITE_DE_CHAVES) {
            return;
        }

        tentativas.entrySet().removeIf(entrada -> {
            Deque<Instant> fila = entrada.getValue();

            synchronized (fila) {
                descartarAntigas(fila, janela);
                return fila.isEmpty();
            }
        });
    }
}

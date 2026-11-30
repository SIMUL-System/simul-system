package com.simulsystem.backend.core.exception;

/** Muitas tentativas seguidas de uma ação protegida, como o login (vira 429). */
public class MuitasTentativasException extends RuntimeException {

    public MuitasTentativasException(String message) {
        super(message);
    }
}

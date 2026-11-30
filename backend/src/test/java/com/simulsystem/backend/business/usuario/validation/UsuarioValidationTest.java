package com.simulsystem.backend.business.usuario.validation;

import com.simulsystem.backend.business.usuario.repository.UsuarioRepository;
import com.simulsystem.backend.core.exception.ConteudoInvalidoException;
import com.simulsystem.backend.core.security.CriptografiaDados;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** Limite de 72 bytes do BCrypt e conferência da confirmação de senha. */
class UsuarioValidationTest {

    private final UsuarioValidation validation = new UsuarioValidation(
            mock(UsuarioRepository.class),
            new CriptografiaDados("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="));

    @Test
    void deveContarBytesENaoCaracteres() {
        assertTrue(UsuarioValidation.senhaCabeNoBcrypt("a".repeat(72)));
        assertFalse(UsuarioValidation.senhaCabeNoBcrypt("a".repeat(73)));

        // "ç" ocupa 2 bytes: 36 cabem (72 bytes), 37 não (74 bytes).
        assertTrue(UsuarioValidation.senhaCabeNoBcrypt("ç".repeat(36)));
        assertFalse(UsuarioValidation.senhaCabeNoBcrypt("ç".repeat(37)));
        assertFalse(UsuarioValidation.senhaCabeNoBcrypt(null));
    }

    @Test
    void deveRecusarSenhaNovaAcimaDoLimiteCom400() {
        assertThrows(ConteudoInvalidoException.class, () -> validation.validarTamanhoSenha("ç".repeat(40)));
        assertDoesNotThrow(() -> validation.validarTamanhoSenha("SenhaSegura123!"));
    }

    @Test
    void deveConferirConfirmacaoDaSenha() {
        assertTrue(validation.senhasCoincidem("abc12345", "abc12345"));
        assertFalse(validation.senhasCoincidem("abc12345", "abc12346"));
        assertFalse(validation.senhasCoincidem(null, "abc12345"));
    }
}

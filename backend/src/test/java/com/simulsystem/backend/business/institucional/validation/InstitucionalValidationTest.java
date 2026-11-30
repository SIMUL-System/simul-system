package com.simulsystem.backend.business.institucional.validation;

import com.simulsystem.backend.business.institucional.repository.FotoInstituicaoRepository;
import com.simulsystem.backend.business.institucional.repository.IntegranteRepository;
import com.simulsystem.backend.core.exception.ConteudoInvalidoException;
import com.simulsystem.backend.core.exception.ConteudoNaoEncontradoException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

/** Regras do "Quem somos": link do perfil, legenda e ordem completa. */
class InstitucionalValidationTest {

    private final InstitucionalValidation validation = new InstitucionalValidation(
            mock(FotoInstituicaoRepository.class),
            mock(IntegranteRepository.class));

    @Test
    void deveAceitarLinkWebELimparEspacos() {
        assertEquals("https://linkedin.com/in/equipe", validation.validarLink("  https://linkedin.com/in/equipe "));
        assertNull(validation.validarLink("   "));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "javascript:alert(1)",
            "data:text/html,<script>alert(1)</script>",
            "linkedin.com/in/equipe",
            "ftp://exemplo.com"
    })
    void deveRecusarLinkQueNaoEWeb(String link) {
        assertThrows(ConteudoInvalidoException.class, () -> validation.validarLink(link));
    }

    @Test
    void deveExigirLegendaDeAte200Caracteres() {
        assertThrows(ConteudoInvalidoException.class, () -> validation.validarLegenda(" "));
        assertThrows(ConteudoInvalidoException.class, () -> validation.validarLegenda("a".repeat(201)));
        assertEquals("Laboratório", validation.validarLegenda(" Laboratório "));
    }

    @Test
    void deveExigirOrdemComExatamenteOsMesmosIds() {
        assertDoesNotThrow(() -> validation.validarOrdemCompleta(List.of(1L, 2L, 3L), List.of(3L, 1L, 2L)));
        // Lista desatualizada (faltando ou repetindo id) vira 404 "recarregue a página".
        assertThrows(ConteudoNaoEncontradoException.class,
                () -> validation.validarOrdemCompleta(List.of(1L, 2L, 3L), List.of(1L, 2L)));
        assertThrows(ConteudoNaoEncontradoException.class,
                () -> validation.validarOrdemCompleta(List.of(1L, 2L), List.of(1L, 1L)));
    }
}

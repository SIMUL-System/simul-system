package com.simulsystem.backend.business.notificacao.validation;

import com.simulsystem.backend.business.notificacao.model.PushSubscription;
import com.simulsystem.backend.business.notificacao.repository.PushSubscriptionRepository;
import com.simulsystem.backend.business.usuario.model.Usuario;
import com.simulsystem.backend.core.exception.ConteudoInvalidoException;
import com.simulsystem.backend.core.exception.PushSubscriptionEmUsoException;
import com.simulsystem.backend.core.exception.PushSubscriptionNaoEncontradaException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Endpoint do Web Push (proteção contra SSRF) e dono da inscrição. */
class PushSubscriptionValidationTest {

    private final PushSubscriptionRepository repository = mock(PushSubscriptionRepository.class);
    private final PushSubscriptionValidation validation = new PushSubscriptionValidation(repository);

    @ParameterizedTest
    @ValueSource(strings = {
            "https://fcm.googleapis.com/fcm/send/abc123",
            "https://updates.push.services.mozilla.com/wpush/v2/abc123",
            "https://wns2-bl2p.notify.windows.com/w/?token=abc",
            "https://web.push.apple.com/QGuQ"
    })
    void deveAceitarServicosDePushDosNavegadores(String endpoint) {
        assertDoesNotThrow(() -> validation.validarEndpoint(endpoint));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://fcm.googleapis.com/fcm/send/abc",
            "https://169.254.169.254/latest/meta-data",
            "https://localhost/push",
            "https://10.0.0.5/push",
            "https://fcm.googleapis.com.atacante.com/x",
            "https://atacantefcm.googleapis.com.br/x",
            "https://fcm.googleapis.com:8443/x",
            "https://usuario@fcm.googleapis.com/x",
            "file:///etc/passwd",
            "nao e uma url"
    })
    void deveRecusarEnderecosQueNaoSaoDeServicosDePush(String endpoint) {
        assertThrows(ConteudoInvalidoException.class, () -> validation.validarEndpoint(endpoint));
    }

    @Test
    void naoDeveDeixarUmNavegadorDeOutraContaSerReaproveitado() {
        when(repository.findByEndpoint("https://fcm.googleapis.com/fcm/send/abc"))
                .thenReturn(Optional.of(inscricaoDoUsuario(1L)));

        assertThrows(PushSubscriptionEmUsoException.class,
                () -> validation.buscarInscricaoDoUsuario("https://fcm.googleapis.com/fcm/send/abc", 2L));
    }

    @Test
    void deveDevolverAInscricaoDoProprioUsuario() {
        when(repository.findByEndpoint("https://fcm.googleapis.com/fcm/send/abc"))
                .thenReturn(Optional.of(inscricaoDoUsuario(1L)));

        assertTrue(validation.buscarInscricaoDoUsuario("https://fcm.googleapis.com/fcm/send/abc", 1L).isPresent());
    }

    @Test
    void naoDeveRemoverInscricaoDeOutraConta() {
        when(repository.findByEndpoint("https://fcm.googleapis.com/fcm/send/abc"))
                .thenReturn(Optional.of(inscricaoDoUsuario(1L)));

        assertThrows(PushSubscriptionNaoEncontradaException.class,
                () -> validation.buscarParaRemocao("https://fcm.googleapis.com/fcm/send/abc", 2L));
    }

    private PushSubscription inscricaoDoUsuario(Long usuarioId) {
        Usuario usuario = new Usuario();
        usuario.setId(usuarioId);

        PushSubscription inscricao = new PushSubscription();
        inscricao.setUsuario(usuario);
        inscricao.setEndpoint("https://fcm.googleapis.com/fcm/send/abc");
        return inscricao;
    }
}

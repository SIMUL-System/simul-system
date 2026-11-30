package com.simulsystem.backend.business.notificacao.validation;

import com.simulsystem.backend.business.notificacao.model.PushSubscription;
import com.simulsystem.backend.business.notificacao.repository.PushSubscriptionRepository;
import com.simulsystem.backend.core.exception.ConteudoInvalidoException;
import com.simulsystem.backend.core.exception.PushSubscriptionEmUsoException;
import com.simulsystem.backend.core.exception.PushSubscriptionNaoEncontradaException;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Regras da inscrição de navegador para Web Push. */
@Component
public class PushSubscriptionValidation {

    /**
     * Serviços de push dos navegadores (Chrome/Edge/Opera, Firefox, Windows e Safari).
     * O servidor faz uma requisição para o endpoint a cada lembrete; sem esta lista,
     * qualquer pessoa cadastrada poderia apontá-lo para um endereço interno (SSRF).
     */
    private static final List<String> SERVICOS_DE_PUSH = List.of(
            "fcm.googleapis.com",
            "push.services.mozilla.com",
            "notify.windows.com",
            "push.apple.com"
    );

    private static final String ENDPOINT_INVALIDO =
            "Este navegador informou um endereço de notificação que o SIMUL não aceita.";

    private final PushSubscriptionRepository pushSubscriptionRepository;

    public PushSubscriptionValidation(PushSubscriptionRepository pushSubscriptionRepository) {
        this.pushSubscriptionRepository = pushSubscriptionRepository;
    }

    /** Aceita só https, porta padrão e host de um serviço de push conhecido (ou subdomínio dele). */
    public void validarEndpoint(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            throw new ConteudoInvalidoException(ENDPOINT_INVALIDO);
        }

        URI uri;

        try {
            uri = new URI(endpoint.trim());
        } catch (URISyntaxException exception) {
            throw new ConteudoInvalidoException(ENDPOINT_INVALIDO);
        }

        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        boolean portaPadrao = uri.getPort() == -1 || uri.getPort() == 443;

        if (!https || !portaPadrao || uri.getHost() == null || uri.getUserInfo() != null) {
            throw new ConteudoInvalidoException(ENDPOINT_INVALIDO);
        }

        String host = uri.getHost().toLowerCase(Locale.ROOT);
        boolean conhecido = SERVICOS_DE_PUSH.stream()
                .anyMatch(servico -> host.equals(servico) || host.endsWith("." + servico));

        if (!conhecido) {
            throw new ConteudoInvalidoException(ENDPOINT_INVALIDO);
        }
    }

    /**
     * Inscrição já existente para o endpoint, se houver.
     * Um navegador só pode estar ligado a uma conta: se for de outra, gera 409.
     */
    public Optional<PushSubscription> buscarInscricaoDoUsuario(String endpoint, Long usuarioId) {
        Optional<PushSubscription> existente = pushSubscriptionRepository.findByEndpoint(endpoint);

        existente.ifPresent(inscricao -> {
            if (!inscricao.getUsuario().getId().equals(usuarioId)) {
                throw new PushSubscriptionEmUsoException("Este navegador já está associado a outra conta.");
            }
        });

        return existente;
    }

    /** Inscrição do usuário para remoção; 404 se não existir ou não for dele. */
    public PushSubscription buscarParaRemocao(String endpoint, Long usuarioId) {
        return pushSubscriptionRepository.findByEndpoint(endpoint)
                .filter(inscricao -> inscricao.getUsuario().getId().equals(usuarioId))
                .orElseThrow(() -> new PushSubscriptionNaoEncontradaException(
                        "Este navegador não está inscrito nesta conta."));
    }
}

package com.simulsystem.backend.business.notificacao.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Dados que o navegador gera ao aceitar notificações (endpoint e chaves).
 * O endpoint também é conferido em PushSubscriptionValidation: só são aceitos
 * os endereços dos serviços de push dos navegadores.
 */
public record PushSubscriptionRequestDTO(

        @NotBlank(message = "O endpoint da subscription é obrigatório.")
        @Size(max = 1000, message = "O endpoint da subscription é longo demais.")
        String endpoint,

        @NotBlank(message = "A chave p256dh é obrigatória.")
        @Size(max = 200, message = "A chave p256dh é inválida.")
        String p256dh,

        @NotBlank(message = "A chave auth é obrigatória.")
        @Size(max = 200, message = "A chave auth é inválida.")
        String auth
) {
}

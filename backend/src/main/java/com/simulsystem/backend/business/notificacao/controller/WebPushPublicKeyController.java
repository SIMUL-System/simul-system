package com.simulsystem.backend.business.notificacao.controller;

import com.simulsystem.backend.business.notificacao.model.CanalNotificacao;
import com.simulsystem.backend.business.notificacao.service.EnvioNotificacaoService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Entrega ao front a chave pública VAPID, necessária para inscrever o navegador. */
@RestController
@RequestMapping("/api/notificacoes/push")
public class WebPushPublicKeyController {

    private final String publicKey;
    private final EnvioNotificacaoService envioNotificacaoService;

    public WebPushPublicKeyController(
            @Value("${simul.webpush.vapid.public-key:}") String publicKey,
            EnvioNotificacaoService envioNotificacaoService) {
        this.publicKey = publicKey;
        this.envioNotificacaoService = envioNotificacaoService;
    }

    /**
     * GET /public-key (público): {"disponivel": true, "publicKey": "..."}.
     * Sem as chaves VAPID no servidor: {"disponivel": false, "publicKey": ""}.
     */
    @GetMapping("/public-key")
    public ResponseEntity<Map<String, Object>> obterChavePublica() {
        boolean disponivel = envioNotificacaoService.canalDisponivel(CanalNotificacao.WEB_PUSH);

        return ResponseEntity.ok(Map.of(
                "disponivel", disponivel,
                "publicKey", disponivel ? publicKey : ""
        ));
    }
}

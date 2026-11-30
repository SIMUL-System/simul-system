package com.simulsystem.backend.core.config;

import nl.martijndwars.webpush.PushService;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import java.security.GeneralSecurityException;
import java.security.Security;

/**
 * Cliente de Web Push assinado com as chaves VAPID. É opcional: só é criado
 * quando as três variáveis WEB_PUSH_VAPID_* estão preenchidas (WebPushConfigurado).
 */
@Configuration
public class WebPushConfig {

    @Bean
    @Conditional(WebPushConfigurado.class)
    public PushService pushService(
            @Value("${simul.webpush.vapid.public-key}") String chavePublica,
            @Value("${simul.webpush.vapid.private-key}") String chavePrivada,
            @Value("${simul.webpush.vapid.subject}") String subject) throws GeneralSecurityException {
        // A biblioteca de Web Push usa a criptografia de curva elíptica do Bouncy Castle.
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }

        return new PushService(chavePublica, chavePrivada, subject);
    }
}

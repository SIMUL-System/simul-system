package com.simulsystem.backend.core.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Condição do canal Web Push: só existe quando as três variáveis VAPID estão
 * preenchidas. Sem elas a aplicação sobe normalmente, o lembrete por e-mail
 * continua funcionando e o front mostra o canal do navegador como indisponível.
 */
public class WebPushConfigurado implements Condition {

    static final String CHAVE_PUBLICA = "simul.webpush.vapid.public-key";
    static final String CHAVE_PRIVADA = "simul.webpush.vapid.private-key";
    static final String SUBJECT = "simul.webpush.vapid.subject";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Environment ambiente = context.getEnvironment();

        return preenchida(ambiente, CHAVE_PUBLICA)
                && preenchida(ambiente, CHAVE_PRIVADA)
                && preenchida(ambiente, SUBJECT);
    }

    private static boolean preenchida(Environment ambiente, String propriedade) {
        String valor = ambiente.getProperty(propriedade);
        return valor != null && !valor.isBlank();
    }
}

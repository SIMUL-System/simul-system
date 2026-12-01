package com.simulsystem.backend;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Sobe a aplicação inteira contra um PostgreSQL de verdade (no CI, o serviço
 * do GitHub Actions). É o único teste que garante, de uma vez, que:
 * <ul>
 *   <li>as migrations V1 a V6 rodam do zero sem erro (inclusive a V6 em Java);</li>
 *   <li>as entidades batem com o banco ({@code ddl-auto=validate});</li>
 *   <li>todos os beans são criados com as variáveis de ambiente do CI.</li>
 * </ul>
 * Precisa de DB_URL, JWT_SECRET, SIMUL_DADOS_CHAVE e SMTP_FROM definidos.
 */
@Tag("integracao")
@SpringBootTest
@ActiveProfiles("test")
class ContextoEMigracoesTest {

    @Test
    void deveSubirAAplicacaoEAplicarAsMigrations() {
        // Se o contexto subir, as migrations rodaram e o esquema foi validado.
    }
}

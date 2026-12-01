package com.simulsystem.backend.integracao;

import com.simulsystem.backend.business.notificacao.metricas.MetricasNotificacao;
import com.simulsystem.backend.core.observabilidade.CorrelacaoRequisicaoFilter;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Observabilidade com a aplicação inteira e o PostgreSQL real: saúde (usada
 * pela Render e pelo docker-compose), sondas de orquestrador, ID de correlação
 * e acesso às métricas.
 */
@Tag("integracao")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ObservabilidadeIntegracaoTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void saudeDeveSerPublicaEConferirOBanco() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                // Detalhes (banco, disco) só para ADMIN.
                .andExpect(jsonPath("$.components").doesNotExist());

        mockMvc.perform(get("/actuator/health")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.db.status").value("UP"));
    }

    @Test
    void sondasDeVidaEProntidaoDevemResponder() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void todaRespostaDeveTrazerOIdDaRequisicao() throws Exception {
        mockMvc.perform(get("/api/status"))
                .andExpect(header().string(CorrelacaoRequisicaoFilter.CABECALHO,
                        matchesPattern("[0-9a-f-]{36}")));

        mockMvc.perform(get("/api/status")
                        .header(CorrelacaoRequisicaoFilter.CABECALHO, "teste-correlacao-123"))
                .andExpect(header().string(CorrelacaoRequisicaoFilter.CABECALHO, "teste-correlacao-123"));
    }

    @Test
    void metricasDevemExigirAdmin() throws Exception {
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/metrics")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USUARIO"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminDeveLerAsMetricasDosLembretes() throws Exception {
        mockMvc.perform(get("/actuator/metrics/" + MetricasNotificacao.LEMBRETES)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(MetricasNotificacao.LEMBRETES))
                .andExpect(jsonPath("$.availableTags[*].tag", hasItem("situacao")));
    }
}

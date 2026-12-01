package com.simulsystem.backend.core.observabilidade;

import jakarta.servlet.FilterChain;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelacaoRequisicaoFilterTest {

    private final CorrelacaoRequisicaoFilter filtro = new CorrelacaoRequisicaoFilter();

    @Test
    void deveGerarIdQuandoARequisicaoNaoTraz() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> idNoLog = new AtomicReference<>();

        filtro.doFilter(new MockHttpServletRequest("GET", "/api/status"), response,
                capturarIdDoLog(idNoLog));

        String id = response.getHeader(CorrelacaoRequisicaoFilter.CABECALHO);
        assertThat(id).matches("[0-9a-f-]{36}");
        assertThat(idNoLog.get()).isEqualTo(id);
    }

    @Test
    void deveReaproveitarIdValidoRecebidoDoProxy() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/status");
        request.addHeader(CorrelacaoRequisicaoFilter.CABECALHO, "4f2a9c0d1e7b4a55b3c6d8e9f0a1b2c3");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> idNoLog = new AtomicReference<>();

        filtro.doFilter(request, response, capturarIdDoLog(idNoLog));

        assertThat(response.getHeader(CorrelacaoRequisicaoFilter.CABECALHO))
                .isEqualTo("4f2a9c0d1e7b4a55b3c6d8e9f0a1b2c3");
        assertThat(idNoLog.get()).isEqualTo("4f2a9c0d1e7b4a55b3c6d8e9f0a1b2c3");
    }

    @Test
    void deveTrocarIdQueTentaInjetarTextoNoLog() {
        String id = CorrelacaoRequisicaoFilter.idDaRequisicao("abc\nERROR falso no log");

        assertThat(id).doesNotContain("\n").matches("[0-9a-f-]{36}");
    }

    @Test
    void deveRecusarIdCurtoOuLongoDemais() {
        assertThat(CorrelacaoRequisicaoFilter.idDaRequisicao("abc")).hasSize(36);
        assertThat(CorrelacaoRequisicaoFilter.idDaRequisicao("a".repeat(65))).hasSize(36);
    }

    @Test
    void deveLimparOIdDoLogAoFinalDaRequisicao() throws Exception {
        filtro.doFilter(new MockHttpServletRequest("GET", "/api/status"),
                new MockHttpServletResponse(), (req, res) -> { });

        assertThat(MDC.get(CorrelacaoRequisicaoFilter.CHAVE_MDC)).isNull();
    }

    private static FilterChain capturarIdDoLog(AtomicReference<String> destino) {
        return (req, res) -> destino.set(MDC.get(CorrelacaoRequisicaoFilter.CHAVE_MDC));
    }
}

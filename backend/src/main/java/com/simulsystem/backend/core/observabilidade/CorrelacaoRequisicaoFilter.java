package com.simulsystem.backend.core.observabilidade;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Dá a cada requisição um ID de correlação, que aparece em todas as linhas
 * de log daquela requisição (logging.pattern.level) e volta no cabeçalho
 * X-Request-Id da resposta.
 *
 * Se quem chamou já mandou um X-Request-Id válido (por exemplo, o Nginx do
 * docker-compose ou o proxy da Render), ele é reaproveitado: assim a mesma
 * requisição pode ser seguida do proxy até o back-end. Valor inválido é
 * trocado por um novo, para ninguém injetar texto no log.
 *
 * Roda antes de todos os filtros (inclusive o Spring Security), para que os
 * logs de autenticação também levem o ID.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelacaoRequisicaoFilter extends OncePerRequestFilter {

    public static final String CABECALHO = "X-Request-Id";
    public static final String CHAVE_MDC = "requestId";

    private static final Pattern ID_VALIDO = Pattern.compile("[A-Za-z0-9-]{8,64}");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String id = idDaRequisicao(request.getHeader(CABECALHO));

        MDC.put(CHAVE_MDC, id);
        response.setHeader(CABECALHO, id);

        try {
            filterChain.doFilter(request, response);
        } finally {
            // A thread volta para o pool: o ID não pode vazar para a próxima requisição.
            MDC.remove(CHAVE_MDC);
        }
    }

    /** Reaproveita o ID recebido se for seguro; senão gera um novo. */
    static String idDaRequisicao(String recebido) {
        if (recebido != null && ID_VALIDO.matcher(recebido).matches()) {
            return recebido;
        }

        return UUID.randomUUID().toString();
    }
}

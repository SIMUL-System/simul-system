package com.simulsystem.backend.sistema;

import com.simulsystem.backend.business.notificacao.email.EmailGateway;

import com.jayway.jsonpath.JsonPath;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base dos testes de sistema (fim a fim): a aplicação sobe inteira, com o
 * PostgreSQL de verdade, as migrations V1–V6, a segurança JWT e todos os
 * services reais. As chamadas passam pela API HTTP exatamente como o front faz.
 *
 * <p>Só o transporte de e-mail é substituído por um dublê ({@link EmailGateway}),
 * para o teste ler o link de confirmação e o lembrete sem enviar mensagem de
 * verdade. Cada execução usa e-mails únicos e apaga o que criou no fim.
 */
abstract class FluxoDeSistemaBase {

    protected static final String SENHA = "SenhaDeTeste123!";

    private static final Pattern TOKEN_NO_LINK = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired
    protected MockMvc mockMvc;

    @MockitoBean
    protected EmailGateway emailGateway;

    /** E-mail único por execução, para não colidir com dados do banco local. */
    protected String emailUnico(String prefixo) {
        return prefixo + "-" + UUID.randomUUID().toString().substring(0, 8) + "@simul-teste.local";
    }

    /** POST /api/usuarios: cria a conta (201) aceitando os termos. */
    protected void cadastrar(String nome, String email) throws Exception {
        mockMvc.perform(post("/api/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome": "%s", "email": "%s", "senha": "%s",
                                 "aceiteTermos": true, "versaoTermos": "2026-11"}
                                """.formatted(nome, email, SENHA)))
                .andExpect(status().isCreated());
    }

    /** Lê o token do último e-mail enviado para o endereço que contém o trecho do link. */
    protected String tokenDoUltimoEmail(String email, String trechoDoLink) {
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(emailGateway, atLeastOnce()).enviar(eq(email), anyString(), texto.capture());

        List<String> textos = texto.getAllValues();

        for (int i = textos.size() - 1; i >= 0; i--) {
            if (textos.get(i).contains(trechoDoLink)) {
                Matcher matcher = TOKEN_NO_LINK.matcher(textos.get(i));
                assertTrue(matcher.find(), "O e-mail não trouxe o token no link.");
                return matcher.group(1);
            }
        }

        throw new AssertionError("Nenhum e-mail com o link " + trechoDoLink + " foi enviado para " + email);
    }

    /** POST /api/usuarios/verificar-email com o token do e-mail de confirmação. */
    protected void confirmarEmail(String email) throws Exception {
        String token = tokenDoUltimoEmail(email, "/verificar-email?token=");

        mockMvc.perform(post("/api/usuarios/verificar-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\": \"%s\"}".formatted(token)))
                .andExpect(status().isOk());
    }

    /** POST /api/auth/login e devolve o JWT. */
    protected String entrar(String email, String senha) throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"senha\": \"%s\"}".formatted(email, senha)))
                .andExpect(status().isOk())
                .andReturn();

        return JsonPath.read(corpo(resultado), "$.token");
    }

    /** Cadastro, confirmação de e-mail e login, como faria um morador novo. */
    protected String criarContaConfirmadaEEntrar(String nome, String email) throws Exception {
        cadastrar(nome, email);
        confirmarEmail(email);
        return entrar(email, SENHA);
    }

    /** DELETE /api/usuarios/me: o próprio usuário apaga a conta (limpeza do teste). */
    protected void excluirConta(String token, String senha) throws Exception {
        mockMvc.perform(delete("/api/usuarios/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senha\": \"%s\"}".formatted(senha)))
                .andExpect(status().isNoContent());
    }

    protected String bearer(String token) {
        return "Bearer " + token;
    }

    protected String corpo(MvcResult resultado) throws Exception {
        return resultado.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}

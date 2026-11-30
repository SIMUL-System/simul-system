package com.simulsystem.backend.business.usuario.service;

import com.simulsystem.backend.business.notificacao.strategy.EmailNotificacaoStrategy;
import com.simulsystem.backend.business.usuario.dto.RecuperacaoSenhaResponseDTO;
import com.simulsystem.backend.business.usuario.dto.RedefinicaoSenhaRequestDTO;
import com.simulsystem.backend.business.usuario.model.TokenRecuperacaoSenha;
import com.simulsystem.backend.business.usuario.model.Usuario;
import com.simulsystem.backend.business.usuario.repository.TokenRecuperacaoSenhaRepository;
import com.simulsystem.backend.business.usuario.repository.UsuarioRepository;
import com.simulsystem.backend.business.usuario.validation.UsuarioValidation;
import com.simulsystem.backend.core.config.LinkFrontend;
import com.simulsystem.backend.core.exception.EnvioEmailException;
import com.simulsystem.backend.core.security.CriptografiaDados;
import com.simulsystem.backend.core.security.LimiteTentativas;
import com.simulsystem.backend.core.security.TokenSeguro;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Recuperação de senha: resposta neutra, limite de pedidos e regras do link. */
@ExtendWith(MockitoExtension.class)
class RecuperacaoSenhaServiceImplTest {

    private static final String CHAVE = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
    private static final String TOKEN = "token-de-recuperacao-com-mais-de-32-caracteres";

    /** 24/11/2026 12:00 em São Paulo. */
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 24, 12, 0);

    @Mock
    private TokenRecuperacaoSenhaRepository tokenRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailNotificacaoStrategy emailNotificacaoStrategy;

    private final TokenSeguro tokenSeguro = new TokenSeguro();

    private RecuperacaoSenhaServiceImpl service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-24T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        CriptografiaDados criptografia = new CriptografiaDados(CHAVE);

        service = new RecuperacaoSenhaServiceImpl(
                tokenRepository,
                usuarioRepository,
                new UsuarioValidation(usuarioRepository, criptografia),
                passwordEncoder,
                emailNotificacaoStrategy,
                tokenSeguro,
                new LinkFrontend("http://localhost:5173"),
                clock,
                60,
                criptografia,
                new LimiteTentativas(clock));
    }

    @Test
    void naoDeveEnviarNadaQuandoOEmailNaoExiste() {
        when(usuarioRepository.findByEmailHash(any())).thenReturn(Optional.empty());

        service.solicitarRecuperacao("ninguem@simul.local");

        verifyNoInteractions(emailNotificacaoStrategy);
        verify(tokenRepository, never()).save(any());
    }

    @Test
    void deveEnviarOLinkParaContaAtiva() {
        when(usuarioRepository.findByEmailHash(any())).thenReturn(Optional.of(conta(true)));

        service.solicitarRecuperacao("morador@simul.local");

        verify(tokenRepository).save(any(TokenRecuperacaoSenha.class));
        verify(emailNotificacaoStrategy).enviar(any(), any(), any());
    }

    @Test
    void deveLimitarOsPedidosATresPorHora() {
        when(usuarioRepository.findByEmailHash(any())).thenReturn(Optional.of(conta(true)));

        for (int pedido = 0; pedido < 4; pedido++) {
            service.solicitarRecuperacao("morador@simul.local");
        }

        verify(emailNotificacaoStrategy, times(3)).enviar(any(), any(), any());
    }

    @Test
    void naoDeveRevelarFalhaDoProvedorParaContaExistente() {
        when(usuarioRepository.findByEmailHash(any())).thenReturn(Optional.of(conta(true)));
        doThrow(new EnvioEmailException("provedor fora do ar"))
                .when(emailNotificacaoStrategy).enviar(any(), any(), any());

        assertDoesNotThrow(() -> service.solicitarRecuperacao("morador@simul.local"));
    }

    @Test
    void deveRedefinirASenhaComLinkValido() {
        TokenRecuperacaoSenha token = token(AGORA.plusMinutes(30), conta(true));
        when(tokenRepository.findByTokenHashAndUtilizadoFalse(tokenSeguro.hash(TOKEN))).thenReturn(Optional.of(token));
        when(passwordEncoder.encode("novaSenha123")).thenReturn("hash-novo");

        RecuperacaoSenhaResponseDTO resposta =
                service.redefinirSenha(new RedefinicaoSenhaRequestDTO(TOKEN, "novaSenha123", "novaSenha123"));

        assertTrue(resposta.sucesso());
        assertEquals("hash-novo", token.getUsuario().getSenha());
        assertTrue(token.getUtilizado());
    }

    @Test
    void deveRecusarLinkExpirado() {
        TokenRecuperacaoSenha token = token(AGORA.minusMinutes(1), conta(true));
        when(tokenRepository.findByTokenHashAndUtilizadoFalse(tokenSeguro.hash(TOKEN))).thenReturn(Optional.of(token));

        RecuperacaoSenhaResponseDTO resposta =
                service.redefinirSenha(new RedefinicaoSenhaRequestDTO(TOKEN, "novaSenha123", "novaSenha123"));

        assertFalse(resposta.sucesso());
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void deveRecusarLinkJaUsadoOuInexistente() {
        when(tokenRepository.findByTokenHashAndUtilizadoFalse(tokenSeguro.hash(TOKEN))).thenReturn(Optional.empty());

        RecuperacaoSenhaResponseDTO resposta =
                service.redefinirSenha(new RedefinicaoSenhaRequestDTO(TOKEN, "novaSenha123", "novaSenha123"));

        assertFalse(resposta.sucesso());
    }

    @Test
    void deveRecusarSenhasDiferentesSemConsultarOLink() {
        RecuperacaoSenhaResponseDTO resposta =
                service.redefinirSenha(new RedefinicaoSenhaRequestDTO(TOKEN, "novaSenha123", "outraSenha123"));

        assertFalse(resposta.sucesso());
        verifyNoInteractions(tokenRepository);
    }

    @Test
    void deveRecusarSenhaAcimaDe72Bytes() {
        String senhaLonga = "é".repeat(40);

        RecuperacaoSenhaResponseDTO resposta =
                service.redefinirSenha(new RedefinicaoSenhaRequestDTO(TOKEN, senhaLonga, senhaLonga));

        assertFalse(resposta.sucesso());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void naoDeveRedefinirSenhaDeContaInativa() {
        TokenRecuperacaoSenha token = token(AGORA.plusMinutes(30), conta(false));
        when(tokenRepository.findByTokenHashAndUtilizadoFalse(tokenSeguro.hash(TOKEN))).thenReturn(Optional.of(token));

        RecuperacaoSenhaResponseDTO resposta =
                service.redefinirSenha(new RedefinicaoSenhaRequestDTO(TOKEN, "novaSenha123", "novaSenha123"));

        assertFalse(resposta.sucesso());
        verify(passwordEncoder, never()).encode(any());
    }

    private Usuario conta(boolean ativa) {
        Usuario usuario = new Usuario();
        usuario.setId(5L);
        usuario.setNome("Morador");
        usuario.setEmail("morador@simul.local");
        usuario.setSenha("hash-antigo");
        usuario.setAtivo(ativa);
        return usuario;
    }

    private TokenRecuperacaoSenha token(LocalDateTime expiracao, Usuario usuario) {
        TokenRecuperacaoSenha token = new TokenRecuperacaoSenha();
        token.setUsuario(usuario);
        token.setTokenHash(tokenSeguro.hash(TOKEN));
        token.setDataExpiracao(expiracao);
        token.setUtilizado(false);
        return token;
    }
}

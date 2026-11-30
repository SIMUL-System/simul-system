package com.simulsystem.backend.business.usuario.service;

import com.simulsystem.backend.business.usuario.dto.LoginRequestDTO;
import com.simulsystem.backend.business.usuario.dto.LoginResponseDTO;
import com.simulsystem.backend.business.usuario.dto.UsuarioRequestDTO;
import com.simulsystem.backend.business.usuario.dto.UsuarioResponseDTO;
import com.simulsystem.backend.business.usuario.mapper.UsuarioMapper;
import com.simulsystem.backend.business.usuario.model.PerfilUsuario;
import com.simulsystem.backend.business.usuario.model.Usuario;
import com.simulsystem.backend.business.usuario.repository.UsuarioRepository;
import com.simulsystem.backend.business.usuario.validation.UsuarioValidation;
import com.simulsystem.backend.core.exception.CredenciaisInvalidasException;
import com.simulsystem.backend.core.exception.EmailJaCadastradoException;
import com.simulsystem.backend.core.exception.EmailNaoVerificadoException;
import com.simulsystem.backend.core.exception.EnvioEmailException;
import com.simulsystem.backend.core.exception.MuitasTentativasException;
import com.simulsystem.backend.core.exception.UsuarioNaoEncontradoException;
import com.simulsystem.backend.core.security.CriptografiaDados;
import com.simulsystem.backend.core.security.JwtService;
import com.simulsystem.backend.core.security.LimiteTentativas;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceImplTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private UsuarioMapper usuarioMapper;

    @Mock
    private UsuarioValidation usuarioValidation;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtService jwtService;

    @Mock
    private VerificacaoEmailService verificacaoEmailService;

    private final CriptografiaDados criptografia = new CriptografiaDados("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");

    private final LimiteTentativas limiteTentativas = new LimiteTentativas(Clock.systemUTC());

    private UsuarioServiceImpl usuarioService;

    @BeforeEach
    void setUp() {
        usuarioService = new UsuarioServiceImpl(
                        usuarioRepository,
                        usuarioMapper,
                        usuarioValidation,
                        passwordEncoder,
                        authenticationManager,
                        jwtService,
                        verificacaoEmailService,
                        criptografia,
                        limiteTentativas
                );
    }

    @Test
    void deveCadastrarUsuarioComSenhaCriptografadaEEmailNormalizado() {
        UsuarioRequestDTO requestDTO = new UsuarioRequestDTO("Usuário Teste", "Usuario@SIMUL.Local", "senha123", true, "2026-11");

        Usuario usuario = new Usuario();

        Usuario usuarioSalvo = new Usuario();

        usuarioSalvo.setId(1L);
        usuarioSalvo.setNome("Usuário Teste");
        usuarioSalvo.setEmail("usuario@simul.local");
        usuarioSalvo.setEmailVerificado(false);

        UsuarioResponseDTO responseDTO = new UsuarioResponseDTO(
                        1L,
                        "Usuário Teste",
                        "usuario@simul.local",
                        PerfilUsuario.USUARIO,
                        true,
                        false,
                        "2026-11",
                        null,
                        null,
                        null
                );

        when(usuarioMapper.toEntity(requestDTO)).thenReturn(usuario);

        when(passwordEncoder.encode("senha123")).thenReturn("$2a$10$senhaCriptografada");

        when(usuarioRepository.save(usuario)).thenReturn(usuarioSalvo);

        when(usuarioMapper.toResponseDTO(usuarioSalvo)).thenReturn(responseDTO);

        UsuarioResponseDTO resultado = usuarioService.cadastrar(requestDTO);

        assertSame(responseDTO, resultado);

        verify(usuarioValidation).validarEmailNaoCadastrado("usuario@simul.local");

        verify(passwordEncoder).encode("senha123");

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);

        verify(usuarioRepository).save(captor.capture());

        Usuario usuarioCapturado = captor.getValue();

        assertEquals("usuario@simul.local", usuarioCapturado.getEmail());

        assertEquals(criptografia.indiceEmail("usuario@simul.local"), usuarioCapturado.getEmailHash());

        assertEquals("2026-11", usuarioCapturado.getTermosVersao());

        assertEquals("$2a$10$senhaCriptografada", usuarioCapturado.getSenha());

        assertFalse(usuarioCapturado.getEmailVerificado());

        verify(verificacaoEmailService).enviarVerificacao(usuarioSalvo);
    }

    @Test
    void naoDeveCadastrarQuandoEmailJaEstiverCadastrado() {
        UsuarioRequestDTO requestDTO = new UsuarioRequestDTO("Usuário Teste", "Usuario@SIMUL.Local", "senha123", true, "2026-11");

        doThrow(new EmailJaCadastradoException("Já existe um usuário cadastrado com este e-mail.")).when(
                usuarioValidation
        ).validarEmailNaoCadastrado("usuario@simul.local");

        assertThrows(EmailJaCadastradoException.class, () -> usuarioService.cadastrar(requestDTO));

        verifyNoInteractions(
                usuarioMapper,
                passwordEncoder,
                usuarioRepository,
                authenticationManager,
                jwtService,
                verificacaoEmailService
        );
    }

    @Test
    void deveAutenticarUsuarioVerificadoEGerarTokenJwt() {
        LoginRequestDTO requestDTO = new LoginRequestDTO("Usuario@SIMUL.Local", "senha123");

        Authentication authentication = mock(Authentication.class);

        Usuario usuario = new Usuario();

        usuario.setId(1L);
        usuario.setEmail("usuario@simul.local");
        usuario.setEmailVerificado(true);

        when(authenticationManager.authenticate(any(Authentication.class))).thenReturn(authentication);

        when(usuarioRepository.findByEmailHash(criptografia.indiceEmail("usuario@simul.local"))).thenReturn(Optional.of(usuario));

        when(jwtService.gerarToken(authentication)).thenReturn("token-jwt-teste");

        LoginResponseDTO resultado = usuarioService.autenticar(requestDTO);

        assertEquals("token-jwt-teste", resultado.token());

        assertEquals("Bearer", resultado.tipo());

        verify(jwtService).gerarToken(authentication);
    }

    @Test
    void naoDeveGerarJwtQuandoEmailNaoEstiverVerificado() {
        LoginRequestDTO requestDTO = new LoginRequestDTO("Usuario@SIMUL.Local", "senha123");

        Authentication authentication = mock(Authentication.class);

        Usuario usuario = new Usuario();

        usuario.setId(1L);
        usuario.setEmail("usuario@simul.local");
        usuario.setEmailVerificado(false);

        when(authenticationManager.authenticate(any(Authentication.class))).thenReturn(authentication);

        when(usuarioRepository.findByEmailHash(criptografia.indiceEmail("usuario@simul.local"))).thenReturn(Optional.of(usuario));

        EmailNaoVerificadoException exception = assertThrows(
                        EmailNaoVerificadoException.class,
                        () ->
                                usuarioService
                                        .autenticar(requestDTO)
                );

        assertEquals("Confirme seu e-mail antes de entrar.", exception.getMessage());

        verify(jwtService, never()).gerarToken(any());
    }

    @Test
    void deveLancarCredenciaisInvalidasQuandoAutenticacaoFalhar() {
        LoginRequestDTO requestDTO = new LoginRequestDTO("Usuario@SIMUL.Local", "senha-incorreta");

        when(authenticationManager.authenticate(any(Authentication.class))).thenThrow(
                new BadCredentialsException("Bad credentials")
        );

        CredenciaisInvalidasException exception = assertThrows(
                        CredenciaisInvalidasException.class,
                        () ->
                                usuarioService
                                        .autenticar(requestDTO)
                );

        assertEquals("E-mail ou senha inválidos.", exception.getMessage());

        verifyNoInteractions(jwtService);
    }

    @Test
    void deveBuscarEntidadePorEmailQuandoUsuarioExistir() {
        String emailInformado = "Usuario@SIMUL.Local";

        String emailNormalizado = "usuario@simul.local";

        Usuario usuario = new Usuario();

        usuario.setId(1L);
        usuario.setEmail(emailNormalizado);

        when(usuarioRepository.findByEmailHash(criptografia.indiceEmail(emailNormalizado))).thenReturn(Optional.of(usuario));

        Usuario resultado = usuarioService.buscarEntidadePorEmail(emailInformado);

        assertSame(usuario, resultado);
    }

    @Test
    void deveLancarExcecaoQuandoUsuarioNaoForEncontradoPorEmail() {
        String emailInformado = "Inexistente@SIMUL.Local";

        String emailNormalizado = "inexistente@simul.local";

        when(usuarioRepository.findByEmailHash(criptografia.indiceEmail(emailNormalizado))).thenReturn(Optional.empty());

        assertThrows(UsuarioNaoEncontradoException.class, () -> usuarioService.buscarEntidadePorEmail(emailInformado));
    }

    @Test
    void deveRetornarDtoDoUsuarioAutenticado() {
        String emailInformado = "Usuario@SIMUL.Local";

        String emailNormalizado = "usuario@simul.local";

        Usuario usuario = new Usuario();

        usuario.setId(1L);
        usuario.setEmail(emailNormalizado);
        usuario.setEmailVerificado(true);

        UsuarioResponseDTO responseDTO = new UsuarioResponseDTO(
                        1L,
                        "Usuário Teste",
                        emailNormalizado,
                        PerfilUsuario.USUARIO,
                        true,
                        true,
                        null,
                        null,
                        null,
                        null
                );

        when(usuarioRepository.findByEmailHash(criptografia.indiceEmail(emailNormalizado))).thenReturn(Optional.of(usuario));

        when(usuarioMapper.toResponseDTO(usuario)).thenReturn(responseDTO);

        UsuarioResponseDTO resultado = usuarioService.buscarUsuarioAutenticado(emailInformado);

        assertSame(responseDTO, resultado);
    }

    @Test
    void deveConcluirCadastroMesmoQuandoEmailDeConfirmacaoFalhar() {
        UsuarioRequestDTO requestDTO = new UsuarioRequestDTO("Usuário Teste", "usuario@simul.local", "senha123", true, "2026-11");
        Usuario usuario = new Usuario();
        Usuario usuarioSalvo = new Usuario();
        usuarioSalvo.setId(7L);
        UsuarioResponseDTO responseDTO = new UsuarioResponseDTO(
                7L, "Usuário Teste", "usuario@simul.local",
                PerfilUsuario.USUARIO, true, false, null, null, null, null
        );

        when(usuarioMapper.toEntity(requestDTO)).thenReturn(usuario);
        when(passwordEncoder.encode("senha123")).thenReturn("hash");
        when(usuarioRepository.save(usuario)).thenReturn(usuarioSalvo);
        when(usuarioMapper.toResponseDTO(usuarioSalvo)).thenReturn(responseDTO);
        doThrow(new EnvioEmailException("porta SMTP bloqueada"))
                .when(verificacaoEmailService)
                .enviarVerificacao(usuarioSalvo);

        UsuarioResponseDTO resposta = assertDoesNotThrow(() -> usuarioService.cadastrar(requestDTO));

        assertEquals(7L, resposta.id());
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void deveBloquearLoginDepoisDeCincoSenhasErradas() {
        LoginRequestDTO requestDTO = new LoginRequestDTO("usuario@simul.local", "senha-incorreta");

        when(authenticationManager.authenticate(any(Authentication.class))).thenThrow(
                new BadCredentialsException("Bad credentials")
        );

        for (int tentativa = 0; tentativa < 5; tentativa++) {
            assertThrows(CredenciaisInvalidasException.class, () -> usuarioService.autenticar(requestDTO));
        }

        // A sexta tentativa nem chega a conferir a senha.
        assertThrows(MuitasTentativasException.class, () -> usuarioService.autenticar(requestDTO));
        verify(authenticationManager, times(5)).authenticate(any(Authentication.class));
    }

    @Test
    void deveRecusarSenhaAcimaDe72BytesSemChamarOBcrypt() {
        // 40 caracteres acentuados = 80 bytes em UTF-8.
        LoginRequestDTO requestDTO = new LoginRequestDTO("usuario@simul.local", "é".repeat(40));

        assertThrows(CredenciaisInvalidasException.class, () -> usuarioService.autenticar(requestDTO));

        verifyNoInteractions(authenticationManager);
    }
}

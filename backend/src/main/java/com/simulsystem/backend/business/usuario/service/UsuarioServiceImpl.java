package com.simulsystem.backend.business.usuario.service;

import com.simulsystem.backend.business.usuario.dto.LoginRequestDTO;
import com.simulsystem.backend.business.usuario.dto.LoginResponseDTO;
import com.simulsystem.backend.business.usuario.dto.UsuarioRequestDTO;
import com.simulsystem.backend.business.usuario.dto.UsuarioResponseDTO;
import com.simulsystem.backend.business.usuario.mapper.UsuarioMapper;
import com.simulsystem.backend.business.usuario.model.Usuario;
import com.simulsystem.backend.business.usuario.repository.UsuarioRepository;
import com.simulsystem.backend.business.usuario.validation.UsuarioValidation;
import com.simulsystem.backend.core.exception.CredenciaisInvalidasException;
import com.simulsystem.backend.core.exception.EmailNaoVerificadoException;
import com.simulsystem.backend.core.exception.EnvioEmailException;
import com.simulsystem.backend.core.exception.MuitasTentativasException;
import com.simulsystem.backend.core.exception.UsuarioNaoEncontradoException;
import com.simulsystem.backend.core.security.CriptografiaDados;
import com.simulsystem.backend.core.security.JwtService;
import com.simulsystem.backend.core.security.LimiteTentativas;
import com.simulsystem.backend.core.util.Textos;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;

/** Implementação de UsuarioService. */
@Service
public class UsuarioServiceImpl implements UsuarioService {

    private static final Logger LOG = LoggerFactory.getLogger(UsuarioServiceImpl.class);

    /** Senhas erradas seguidas permitidas por conta antes do bloqueio temporário. */
    private static final int MAXIMO_FALHAS_LOGIN = 5;
    private static final Duration JANELA_FALHAS_LOGIN = Duration.ofMinutes(15);

    private final UsuarioRepository usuarioRepository;
    private final UsuarioMapper usuarioMapper;
    private final UsuarioValidation usuarioValidation;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final VerificacaoEmailService verificacaoEmailService;
    private final CriptografiaDados criptografia;
    private final LimiteTentativas limiteTentativas;

    public UsuarioServiceImpl(
            UsuarioRepository usuarioRepository,
            UsuarioMapper usuarioMapper,
            UsuarioValidation usuarioValidation,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            VerificacaoEmailService verificacaoEmailService,
            CriptografiaDados criptografia,
            LimiteTentativas limiteTentativas
    ) {
        this.usuarioRepository = usuarioRepository;
        this.usuarioMapper = usuarioMapper;
        this.usuarioValidation = usuarioValidation;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.verificacaoEmailService = verificacaoEmailService;
        this.criptografia = criptografia;
        this.limiteTentativas = limiteTentativas;
    }

    @Override
    public UsuarioResponseDTO cadastrar(UsuarioRequestDTO requestDTO) {
        String emailNormalizado = Textos.normalizarEmail(requestDTO.email());

        usuarioValidation.validarEmailNaoCadastrado(emailNormalizado);
        usuarioValidation.validarTamanhoSenha(requestDTO.senha());

        Usuario usuario = usuarioMapper.toEntity(requestDTO);

        usuario.setEmail(emailNormalizado);
        usuario.setEmailHash(criptografia.indiceEmail(emailNormalizado));
        usuario.setTermosAceitosEm(LocalDateTime.now());
        usuario.setTermosVersao(requestDTO.versaoTermos());
        usuario.setSenha(passwordEncoder.encode(requestDTO.senha()));
        usuario.setEmailVerificado(false);

        Usuario usuarioSalvo = usuarioRepository.save(usuario);

        // A conta já foi criada. Se o e-mail falhar agora, o cadastro não
        // deve parecer um erro: a pessoa reenvia a confirmação pela tela
        // de login ("Não recebeu o e-mail?").
        try {
            verificacaoEmailService.enviarVerificacao(usuarioSalvo);
        } catch (EnvioEmailException exception) {
            LOG.warn(
                    "Cadastro {} criado, mas o e-mail de confirmação não foi enviado.",
                    usuarioSalvo.getId(),
                    exception
            );
        }

        return usuarioMapper.toResponseDTO(usuarioSalvo);
    }

    /**
     * Login por e-mail e senha. Depois de 5 senhas erradas em 15 minutos, a
     * conta fica bloqueada para login até a janela passar (429), o que impede
     * testar senhas em sequência. Um login certo zera a contagem.
     */
    @Override
    public LoginResponseDTO autenticar(LoginRequestDTO requestDTO) {
        String emailNormalizado = Textos.normalizarEmail(requestDTO.email());
        String chaveTentativas = "login:" + criptografia.indiceEmail(emailNormalizado);

        if (limiteTentativas.bloqueado(chaveTentativas, MAXIMO_FALHAS_LOGIN, JANELA_FALHAS_LOGIN)) {
            throw new MuitasTentativasException(
                    "Muitas tentativas de login com este e-mail. Aguarde 15 minutos ou use \"Esqueci minha senha\"."
            );
        }

        // Senha acima de 72 bytes nunca é válida (o BCrypt recusaria com erro).
        if (!UsuarioValidation.senhaCabeNoBcrypt(requestDTO.senha())) {
            limiteTentativas.registrar(chaveTentativas, JANELA_FALHAS_LOGIN);
            throw new CredenciaisInvalidasException("E-mail ou senha inválidos.");
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(emailNormalizado, requestDTO.senha())
            );

            Usuario usuario = usuarioRepository
                    .findByEmailHash(criptografia.indiceEmail(emailNormalizado))
                    .orElseThrow(() ->
                            new CredenciaisInvalidasException("E-mail ou senha inválidos.")
                    );

            limiteTentativas.limpar(chaveTentativas);

            if (!Boolean.TRUE.equals(usuario.getEmailVerificado())) {
                throw new EmailNaoVerificadoException("Confirme seu e-mail antes de entrar.");
            }

            String token = jwtService.gerarToken(authentication);

            return new LoginResponseDTO(token, "Bearer");
        } catch (AuthenticationException exception) {
            limiteTentativas.registrar(chaveTentativas, JANELA_FALHAS_LOGIN);
            throw new CredenciaisInvalidasException("E-mail ou senha inválidos.");
        }
    }

    @Override
    public UsuarioResponseDTO buscarUsuarioAutenticado(String email) {
        Usuario usuario = buscarEntidadePorEmail(email);

        return usuarioMapper.toResponseDTO(usuario);
    }

    @Override
    public Usuario buscarEntidadePorEmail(String email) {
        String emailNormalizado = Textos.normalizarEmail(email);

        return usuarioRepository
                .findByEmailHash(criptografia.indiceEmail(emailNormalizado))
                .orElseThrow(() ->
                        new UsuarioNaoEncontradoException("Usuário autenticado não foi encontrado.")
                );
    }
}

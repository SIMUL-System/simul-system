package com.simulsystem.backend.business.usuario.validation;

import com.simulsystem.backend.business.usuario.model.Usuario;
import com.simulsystem.backend.business.usuario.repository.UsuarioRepository;
import com.simulsystem.backend.core.exception.ConteudoInvalidoException;
import com.simulsystem.backend.core.exception.EmailJaCadastradoException;
import com.simulsystem.backend.core.security.CriptografiaDados;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/** Regras do usuário: e-mail único, e-mail confirmado, tamanho da senha e senhas iguais. */
@Component
public class UsuarioValidation {

    /**
     * O BCrypt só considera os primeiros 72 bytes da senha, e o Spring Security
     * recusa senhas maiores com erro. Acentos e símbolos ocupam 2 ou mais bytes,
     * então uma senha de 72 caracteres pode passar do limite.
     */
    public static final int LIMITE_BYTES_SENHA = 72;

    private final UsuarioRepository usuarioRepository;
    private final CriptografiaDados criptografia;

    public UsuarioValidation(UsuarioRepository usuarioRepository, CriptografiaDados criptografia) {
        this.usuarioRepository = usuarioRepository;
        this.criptografia = criptografia;
    }

    /** Impede dois cadastros com o mesmo e-mail. */
    public void validarEmailNaoCadastrado(String email) {
        if (usuarioRepository.existsByEmailHash(criptografia.indiceEmail(email))) {
            throw new EmailJaCadastradoException("Já existe um usuário cadastrado com este e-mail.");
        }
    }

    /** O usuário já confirmou o e-mail? */
    public boolean emailJaVerificado(Usuario usuario) {
        return Boolean.TRUE.equals(usuario.getEmailVerificado());
    }

    /** A senha cabe no limite de 72 bytes do BCrypt? (Nula: não.) */
    public static boolean senhaCabeNoBcrypt(String senha) {
        return senha != null && senha.getBytes(StandardCharsets.UTF_8).length <= LIMITE_BYTES_SENHA;
    }

    /** Recusa (400) uma senha nova que passa de 72 bytes, em vez de deixar o BCrypt falhar (500). */
    public void validarTamanhoSenha(String senha) {
        if (!senhaCabeNoBcrypt(senha)) {
            throw new ConteudoInvalidoException(
                    "A senha é longa demais. Acentos e símbolos ocupam mais espaço: use uma senha um pouco menor."
            );
        }
    }

    /** Nova senha e confirmação são iguais? */
    public boolean senhasCoincidem(String senha, String confirmacaoSenha) {
        if (senha == null || confirmacaoSenha == null) {
            return false;
        }

        return senha.equals(confirmacaoSenha);
    }
}

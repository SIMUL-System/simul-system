package com.simulsystem.backend.core.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Geração e validação do JWT do login (HS256, e-mail no "sub", perfil em "roles"). */
class JwtServiceTest {

    /** 32 bytes em Base64 (mínimo exigido pelo JwtConfig). */
    private static final String SEGREDO = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String OUTRO_SEGREDO = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";

    private final JwtConfig config = new JwtConfig();
    private final JwtProperties propriedades = new JwtProperties(SEGREDO, 3600);
    private final SecretKey chave = config.jwtSecretKey(propriedades);
    private final JwtEncoder encoder = config.jwtEncoder(chave);
    private final JwtDecoder decoder = config.jwtDecoder(chave);
    private final JwtService jwtService = new JwtService(encoder, propriedades);

    @Test
    void deveGerarTokenComEmailPerfilEValidadeConfigurada() {
        Authentication login = UsernamePasswordAuthenticationToken.authenticated(
                "morador@simul.local", null, List.of(new SimpleGrantedAuthority("ROLE_USUARIO")));

        Jwt jwt = decoder.decode(jwtService.gerarToken(login));

        assertEquals("morador@simul.local", jwt.getSubject());
        assertEquals(List.of("USUARIO"), jwt.getClaimAsStringList("roles"));
        assertEquals(Duration.ofHours(1), Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()));
    }

    @Test
    void deveRecusarTokenAssinadoComOutraChave() {
        JwtProperties outras = new JwtProperties(OUTRO_SEGREDO, 3600);
        JwtService outroServico = new JwtService(config.jwtEncoder(config.jwtSecretKey(outras)), outras);
        Authentication login = UsernamePasswordAuthenticationToken.authenticated(
                "invasor@simul.local", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        String tokenFalso = outroServico.gerarToken(login);

        assertThrows(JwtException.class, () -> decoder.decode(tokenFalso));
    }

    @Test
    void deveRecusarTokenExpirado() {
        Instant duasHorasAtras = Instant.now().minus(Duration.ofHours(2));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("morador@simul.local")
                .issuedAt(duasHorasAtras)
                .expiresAt(duasHorasAtras.plus(Duration.ofHours(1)))
                .claim("roles", List.of("USUARIO"))
                .build();
        String expirado = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        assertThrows(JwtException.class, () -> decoder.decode(expirado));
    }

    @Test
    void deveExigirSegredoDePeloMenos256Bits() {
        // 16 bytes em Base64.
        JwtProperties curto = new JwtProperties("MDEyMzQ1Njc4OWFiY2RlZg==", 3600);

        assertThrows(IllegalStateException.class, () -> config.jwtSecretKey(curto));
    }
}

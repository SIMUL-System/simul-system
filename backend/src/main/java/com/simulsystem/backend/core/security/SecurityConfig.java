package com.simulsystem.backend.core.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/** Regras de acesso: rotas públicas, JWT sem sessão e perfis pelo claim "roles". */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** Rotas públicas, sem sessão, JWT nas demais e respostas 401/403 em ProblemDetail. */
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
            JwtAccessDeniedHandler jwtAccessDeniedHandler
    ) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(auth -> auth

                        // Página de erro do Spring: sem isto, qualquer erro
                        // inesperado chegava ao navegador como 401.
                        .requestMatchers("/error").permitAll()

                        // Saúde do serviço (Health Check da Render e ping externo).
                        .requestMatchers(HttpMethod.GET, "/api/status").permitAll()

                        // Actuator: saúde e informações são públicas (só "UP"/"DOWN";
                        // os detalhes aparecem apenas para ADMIN). Métricas e qualquer
                        // outro endpoint do Actuator exigem ADMIN.
                        .requestMatchers(HttpMethod.GET,
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info"
                        ).permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")

                        // Conta sem login: cadastro, confirmação de e-mail, recuperação
                        // de senha e o próprio login.
                        .requestMatchers(HttpMethod.POST,
                                "/api/usuarios",
                                "/api/usuarios/verificar-email",
                                "/api/usuarios/reenviar-verificacao",
                                "/api/usuarios/recuperar-senha",
                                "/api/usuarios/redefinir-senha",
                                "/api/auth/login"
                        ).permitAll()

                        // Consulta pública da coleta, chave do Web Push e página "Quem somos".
                        .requestMatchers(HttpMethod.GET,
                                "/api/rotas/consulta",
                                "/api/rotas/areas",
                                "/api/notificacoes/push/public-key",
                                "/api/institucional",
                                "/api/institucional/imagens/*"
                        ).permitAll()

                        // Painel admin: o perfil é conferido aqui, antes de ler e validar
                        // o corpo do pedido. Assim um usuário comum recebe 403 mesmo
                        // mandando um corpo inválido (o @PreAuthorize dos controllers
                        // continua como segunda barreira).
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")

                        // Todo o resto exige login.
                        .anyRequest().authenticated()
                )
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(jwtAccessDeniedHandler)
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(jwtAccessDeniedHandler)
                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(jwtAuthenticationConverter)
                        )
                );

        return http.build();
    }

    /** Login por e-mail e senha (BCrypt). */
    @Bean
    public AuthenticationManager authenticationManager(
            UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider authenticationProvider = new DaoAuthenticationProvider(userDetailsService);

        authenticationProvider.setPasswordEncoder(passwordEncoder);

        return new ProviderManager(authenticationProvider);
    }

    /** Lê o claim "roles" como ROLE_USUARIO / ROLE_ADMIN. */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter authenticationConverter = new JwtAuthenticationConverter();

        authenticationConverter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);

        return authenticationConverter;
    }
}

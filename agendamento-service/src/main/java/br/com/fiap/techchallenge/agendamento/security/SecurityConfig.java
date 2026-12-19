package br.com.fiap.techchallenge.agendamento.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.JWKSet;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

import java.io.IOException;
import java.io.InputStream;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

/**
 * Configuração de segurança do agendamento-service.
 *
 * <p>São duas cadeias de filtros:
 * <ol>
 *   <li><b>/auth/login</b>: autenticação HTTP Basic (e-mail e senha). Se der certo, o controller devolve um JWT.</li>
 *   <li><b>Demais rotas</b>: OAuth2 Resource Server. Exigem o header {@code Authorization: Bearer <token>}.</li>
 * </ol>
 * As duas são stateless: o servidor não guarda sessão; cada requisição traz as próprias credenciais.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity // ativa @PreAuthorize nos controllers
public class SecurityConfig {

    /** Claim do JWT com a lista de perfis do usuário, por exemplo ["MEDICO"]. */
    public static final String CLAIM_ROLES = "roles";

    /** Claim do JWT com o id do usuário no banco. */
    public static final String CLAIM_USUARIO_ID = "usuarioId";

    private static final String[] ROTAS_PUBLICAS = {
            "/actuator/health/**",
            "/actuator/info",
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs/**"
    };

    /** Cadeia 1: somente o login, com HTTP Basic e limite de tentativas por segundo. */
    @Bean
    @Order(1)
    SecurityFilterChain loginFilterChain(HttpSecurity http, ObjectMapper objectMapper,
                                         RateLimiterRegistry rateLimiters) throws Exception {
        var problemHandler = new ProblemDetailSecurityHandler("Basic realm=\"agendamento-service\"", objectMapper);
        var limiteDeLogin = new LoginRateLimitFilter(rateLimiters.rateLimiter("login"), objectMapper);
        return http
                .securityMatcher("/auth/login")
                .addFilterBefore(limiteDeLogin, BasicAuthenticationFilter.class)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .httpBasic(basic -> basic.authenticationEntryPoint(problemHandler))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(problemHandler))
                .build();
    }

    /** Cadeia 2: todas as outras rotas, protegidas por JWT (Bearer). */
    @Bean
    @Order(2)
    SecurityFilterChain apiFilterChain(HttpSecurity http,
                                       JwtAuthenticationConverter jwtAuthenticationConverter,
                                       ObjectMapper objectMapper) throws Exception {
        var problemHandler = new ProblemDetailSecurityHandler("Bearer", objectMapper);
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(ROTAS_PUBLICAS).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .build();
    }

    /** Hash de senhas com BCrypt (o mesmo algoritmo usado no seed do Flyway). */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Converte o claim "roles" do JWT em authorities do Spring Security:
     * ["MEDICO"] vira ROLE_MEDICO, que é o que hasRole("MEDICO") e @PreAuthorize conferem.
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName(CLAIM_ROLES);
        roles.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    /** Assina os tokens com a chave privada (somente o agendamento-service a possui). */
    @Bean
    JwtEncoder jwtEncoder(@Value("${jwt.public-key}") Resource chavePublica,
                          @Value("${jwt.private-key}") Resource chavePrivada) {
        RSAKey rsaKey = new RSAKey.Builder(lerChavePublica(chavePublica))
                .privateKey(lerChavePrivada(chavePrivada))
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(rsaKey)));
    }

    /** Valida assinatura, expiração e emissor (iss) dos tokens recebidos, usando a chave pública. */
    @Bean
    JwtDecoder jwtDecoder(@Value("${jwt.public-key}") Resource chavePublica,
                          @Value("${jwt.issuer}") String issuer) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(lerChavePublica(chavePublica)).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }

    private static RSAPublicKey lerChavePublica(Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            return RsaKeyConverters.x509().convert(in);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível ler a chave pública do JWT: " + resource, e);
        }
    }

    private static RSAPrivateKey lerChavePrivada(Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            return RsaKeyConverters.pkcs8().convert(in);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível ler a chave privada do JWT: " + resource, e);
        }
    }
}

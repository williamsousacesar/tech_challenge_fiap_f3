package br.com.fiap.techchallenge.notificacao.controller;

import br.com.fiap.techchallenge.notificacao.model.Notificacao;
import br.com.fiap.techchallenge.notificacao.model.TipoNotificacao;
import br.com.fiap.techchallenge.notificacao.repository.NotificacaoRepository;
import br.com.fiap.techchallenge.notificacao.security.ResourceServerConfig;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Segurança e resposta de GET /notificacoes/minhas.
 *
 * <p>Além do {@code jwt()} do spring-security-test, alguns testes usam tokens assinados de verdade
 * com a chave privada de desenvolvimento do agendamento-service, para provar que este serviço
 * aceita os tokens emitidos no login de lá.
 */
@WebMvcTest(NotificacaoController.class)
@Import(ResourceServerConfig.class)
class NotificacaoControllerTest {

    private static final Path CHAVE_PRIVADA_AGENDAMENTO =
            Path.of("..", "agendamento-service", "src", "main", "resources", "keys", "jwt-private.pem");
    private static final Path CHAVE_PUBLICA = Path.of("src", "main", "resources", "keys", "jwt-public.pem");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private NotificacaoRepository repository;

    @Test
    @DisplayName("sem token: 401 em ProblemDetail com WWW-Authenticate: Bearer")
    void semToken() throws Exception {
        mvc.perform(get("/notificacoes/minhas"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Não autenticado"));
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("devolve só as notificações do usuário do token (claim usuarioId)")
    void listaDoUsuarioDoToken() throws Exception {
        when(repository.findByPacienteIdOrderByEnviadaEmDesc(3L)).thenReturn(List.of(
                notificacao(TipoNotificacao.LEMBRETE, "Lembrete de consulta"),
                notificacao(TipoNotificacao.CRIADA, "Consulta agendada")));

        mvc.perform(get("/notificacoes/minhas")
                        .with(jwt().jwt(j -> j.claim("usuarioId", 3L).claim("roles", List.of("PACIENTE")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].tipo").value("LEMBRETE"))
                .andExpect(jsonPath("$[0].assunto").value("Lembrete de consulta"))
                .andExpect(jsonPath("$[0].consultaId").value(10))
                .andExpect(jsonPath("$[0].destinatario").doesNotExist());
    }

    @Test
    @DisplayName("token sem usuarioId: 403")
    void tokenSemUsuarioId() throws Exception {
        mvc.perform(get("/notificacoes/minhas").with(jwt()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acesso negado"));
    }

    @Test
    @DisplayName("token emitido no login do agendamento-service é aceito")
    void tokenDoAgendamento() throws Exception {
        when(repository.findByPacienteIdOrderByEnviadaEmDesc(4L)).thenReturn(List.of());
        String token = assinar(lerChavePrivadaDoAgendamento(), lerChavePublica(), "agendamento-service",
                Instant.now().plus(1, ChronoUnit.HOURS));

        mvc.perform(get("/notificacoes/minhas").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("token de outro emissor: 401")
    void outroEmissor() throws Exception {
        String token = assinar(lerChavePrivadaDoAgendamento(), lerChavePublica(), "outro-servico",
                Instant.now().plus(1, ChronoUnit.HOURS));

        mvc.perform(get("/notificacoes/minhas").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Token inválido ou expirado."));
    }

    @Test
    @DisplayName("token expirado: 401")
    void tokenExpirado() throws Exception {
        String token = assinar(lerChavePrivadaDoAgendamento(), lerChavePublica(), "agendamento-service",
                Instant.now().minus(1, ChronoUnit.HOURS));

        mvc.perform(get("/notificacoes/minhas").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("token assinado com outra chave (falsificado): 401")
    void assinaturaInvalida() throws Exception {
        KeyPairGenerator gerador = KeyPairGenerator.getInstance("RSA");
        gerador.initialize(2048);
        var outroPar = gerador.generateKeyPair();
        String token = assinar((RSAPrivateKey) outroPar.getPrivate(), (RSAPublicKey) outroPar.getPublic(),
                "agendamento-service", Instant.now().plus(1, ChronoUnit.HOURS));

        mvc.perform(get("/notificacoes/minhas").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("health do actuator continua público")
    void healthPublico() throws Exception {
        // Em @WebMvcTest o actuator não sobe; basta confirmar que a rota não exige token (404, não 401).
        mvc.perform(get("/actuator/health")).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------------------------------------

    /** Gera um token com os mesmos claims do login do agendamento (sub, usuarioId, roles). */
    private static String assinar(RSAPrivateKey privada, RSAPublicKey publica, String emissor, Instant expiracao) {
        var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(
                new RSAKey.Builder(publica).privateKey(privada).build())));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emissor)
                .subject("joao.paciente@hospital.com")
                .issuedAt(expiracao.minus(2, ChronoUnit.HOURS))
                .expiresAt(expiracao)
                .claim("usuarioId", 4L)
                .claim("roles", List.of("PACIENTE"))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }

    private static RSAPrivateKey lerChavePrivadaDoAgendamento() throws IOException {
        try (InputStream in = Files.newInputStream(CHAVE_PRIVADA_AGENDAMENTO)) {
            return RsaKeyConverters.pkcs8().convert(in);
        }
    }

    private static RSAPublicKey lerChavePublica() throws IOException {
        try (InputStream in = Files.newInputStream(CHAVE_PUBLICA)) {
            return RsaKeyConverters.x509().convert(in);
        }
    }

    private static Notificacao notificacao(TipoNotificacao tipo, String assunto) {
        return new Notificacao(UUID.randomUUID(), tipo, 10L, 3L, "ana@teste.com", assunto, "texto",
                LocalDateTime.of(2027, 3, 10, 14, 30), Instant.now());
    }
}

package br.com.fiap.techchallenge.agendamento.controller;

import br.com.fiap.techchallenge.agendamento.model.Perfil;
import br.com.fiap.techchallenge.agendamento.model.Usuario;
import br.com.fiap.techchallenge.agendamento.repository.UsuarioRepository;
import br.com.fiap.techchallenge.agendamento.security.JwtService;
import br.com.fiap.techchallenge.agendamento.security.SecurityConfig;
import br.com.fiap.techchallenge.agendamento.security.UsuarioDetailsService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import io.github.resilience4j.springboot3.ratelimiter.autoconfigure.RateLimiterAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Testa o login (HTTP Basic -> JWT) e a proteção das rotas por Bearer token.
 *
 * <p>{@code @WebMvcTest} sobe só a camada web e a segurança, sem banco:
 * o {@link UsuarioRepository} é substituído por um mock.
 */
@WebMvcTest(controllers = AuthController.class,
        // limite alto: aqui o foco é o login, não o rate limiter (que tem teste próprio)
        properties = "resilience4j.ratelimiter.instances.login.limit-for-period=1000")
@ImportAutoConfiguration(RateLimiterAutoConfiguration.class)
@Import({SecurityConfig.class, JwtService.class, UsuarioDetailsService.class})
class AuthControllerTest {

    private static final String EMAIL = "medico@hospital.com";
    private static final String SENHA = "medico123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @BeforeEach
    void configurarUsuario() {
        Usuario medico = new Usuario("Dra. Carla Mendes", EMAIL,
                new BCryptPasswordEncoder().encode(SENHA), Perfil.MEDICO);
        ReflectionTestUtils.setField(medico, "id", 1L);

        when(usuarioRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(medico));
    }

    @Test
    @DisplayName("Login com credenciais válidas devolve 200 e um JWT com os claims esperados")
    void loginComCredenciaisValidas() throws Exception {
        String corpo = mockMvc.perform(post("/auth/login").with(httpBasic(EMAIL, SENHA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        String token = objectMapper.readTree(corpo).get("accessToken").asText();
        Jwt jwt = jwtDecoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo(EMAIL);
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("agendamento-service");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("MEDICO");
        assertThat(((Number) jwt.getClaim("usuarioId")).longValue()).isEqualTo(1L);
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());
        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
    }

    @Test
    @DisplayName("Login com senha errada devolve 401 em ProblemDetail")
    void loginComSenhaErrada() throws Exception {
        mockMvc.perform(post("/auth/login").with(httpBasic(EMAIL, "senha-errada")))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"agendamento-service\""))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."));
    }

    @Test
    @DisplayName("Login com e-mail inexistente devolve 401 com a mesma mensagem da senha errada")
    void loginComUsuarioInexistente() throws Exception {
        mockMvc.perform(post("/auth/login").with(httpBasic("ninguem@hospital.com", SENHA)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."));
    }

    @Test
    @DisplayName("Login sem credenciais devolve 401")
    void loginSemCredenciais() throws Exception {
        mockMvc.perform(post("/auth/login"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("Rota protegida sem token devolve 401 e pede Bearer")
    void rotaProtegidaSemToken() throws Exception {
        mockMvc.perform(get("/consultas"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.title").value("Não autenticado"));
    }

    @Test
    @DisplayName("Rota protegida com token inválido devolve 401")
    void rotaProtegidaComTokenInvalido() throws Exception {
        mockMvc.perform(get("/consultas").header(HttpHeaders.AUTHORIZATION, "Bearer token.invalido.aqui"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Token inválido ou expirado."));
    }

    @Test
    @DisplayName("Rota protegida com token válido passa pela segurança (404 porque a rota ainda não existe)")
    void rotaProtegidaComTokenValido() throws Exception {
        String corpo = mockMvc.perform(post("/auth/login").with(httpBasic(EMAIL, SENHA)))
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(corpo);

        mockMvc.perform(get("/consultas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + json.get("accessToken").asText()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Basic não é aceito fora do /auth/login: as demais rotas exigem Bearer")
    void basicNaoValeNasDemaisRotas() throws Exception {
        mockMvc.perform(get("/consultas").with(httpBasic(EMAIL, SENHA)))
                .andExpect(status().isUnauthorized());
    }
}

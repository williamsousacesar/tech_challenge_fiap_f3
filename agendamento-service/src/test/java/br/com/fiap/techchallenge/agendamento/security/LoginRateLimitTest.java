package br.com.fiap.techchallenge.agendamento.security;

import br.com.fiap.techchallenge.agendamento.controller.AuthController;
import br.com.fiap.techchallenge.agendamento.model.Perfil;
import br.com.fiap.techchallenge.agendamento.model.Usuario;
import br.com.fiap.techchallenge.agendamento.repository.UsuarioRepository;
import io.github.resilience4j.springboot3.ratelimiter.autoconfigure.RateLimiterAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Rate limiter do login: com limite de 3 tentativas (janela longa para o teste não depender do relógio),
 * a 4ª tentativa recebe 429, inclusive quando as anteriores erraram a senha.
 */
@WebMvcTest(controllers = AuthController.class, properties = {
        "resilience4j.ratelimiter.instances.login.limit-for-period=3",
        "resilience4j.ratelimiter.instances.login.limit-refresh-period=60s"
})
@ImportAutoConfiguration(RateLimiterAutoConfiguration.class)
@Import({SecurityConfig.class, JwtService.class, UsuarioDetailsService.class})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD) // limite "zerado" a cada teste
class LoginRateLimitTest {

    private static final String EMAIL = "medico@hospital.com";
    private static final String SENHA = "medico123";

    @Autowired
    private MockMvc mockMvc;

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
    @DisplayName("Acima do limite de logins por segundo, responde 429 em ProblemDetail com Retry-After")
    void acimaDoLimiteDevolve429() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/auth/login").with(httpBasic(EMAIL, SENHA))).andExpect(status().isOk());
        }

        mockMvc.perform(post("/auth/login").with(httpBasic(EMAIL, SENHA)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.title").value("Limite de tentativas excedido"));
    }

    @Test
    @DisplayName("Tentativas com senha errada também contam (proteção contra força bruta)")
    void senhaErradaTambemConta() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/auth/login").with(httpBasic(EMAIL, "chute-" + i)))
                    .andExpect(status().isUnauthorized());
        }

        // Mesmo com a senha certa, o limite já foi atingido pelos chutes.
        mockMvc.perform(post("/auth/login").with(httpBasic(EMAIL, SENHA)))
                .andExpect(status().isTooManyRequests());
    }
}

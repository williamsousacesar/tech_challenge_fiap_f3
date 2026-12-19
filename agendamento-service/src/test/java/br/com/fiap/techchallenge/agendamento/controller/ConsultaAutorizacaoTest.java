package br.com.fiap.techchallenge.agendamento.controller;

import br.com.fiap.techchallenge.agendamento.dto.ConsultaResponse;
import br.com.fiap.techchallenge.agendamento.dto.PacienteResponse;
import br.com.fiap.techchallenge.agendamento.model.Perfil;
import br.com.fiap.techchallenge.agendamento.model.StatusConsulta;
import br.com.fiap.techchallenge.agendamento.repository.UsuarioRepository;
import br.com.fiap.techchallenge.agendamento.security.SecurityConfig;
import br.com.fiap.techchallenge.agendamento.security.UsuarioDetailsService;
import br.com.fiap.techchallenge.agendamento.security.UsuarioLogado;
import br.com.fiap.techchallenge.agendamento.service.ConsultaService;
import br.com.fiap.techchallenge.agendamento.service.PacienteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import io.github.resilience4j.springboot3.ratelimiter.autoconfigure.RateLimiterAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Matriz de autorização: para cada endpoint e cada perfil, o status esperado.
 *
 * <p>Os services são mocks: aqui só interessa se a segurança deixa passar (2xx) ou barra (401/403).
 * As regras de negócio dos services têm os próprios testes.
 */
@WebMvcTest(controllers = {ConsultaController.class, PacienteController.class})
@ImportAutoConfiguration(RateLimiterAutoConfiguration.class)
@Import({SecurityConfig.class, UsuarioDetailsService.class})
class ConsultaAutorizacaoTest {

    private static final String CONSULTA_JSON = """
            {"pacienteId": 3, "medicoId": 1, "dataHora": "%s", "motivo": "Rotina"}
            """.formatted(LocalDateTime.now().plusDays(7).withNano(0));

    private static final String PRONTUARIO_JSON = """
            {"prontuario": "Paciente em bom estado."}
            """;

    private static final String PACIENTE_JSON = """
            {"nome": "Maria Oliveira", "email": "maria@hospital.com", "senha": "segredo123"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConsultaService consultaService;

    @MockitoBean
    private PacienteService pacienteService;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @BeforeEach
    void configurarMocks() {
        ConsultaResponse consulta = new ConsultaResponse(1L,
                new ConsultaResponse.Pessoa(3L, "Ana Souza"),
                new ConsultaResponse.Pessoa(1L, "Dra. Carla Mendes"),
                LocalDateTime.now().plusDays(7), StatusConsulta.AGENDADA, "Rotina", null,
                LocalDateTime.now(), LocalDateTime.now());

        when(consultaService.criar(any())).thenReturn(consulta);
        when(consultaService.atualizar(anyLong(), any())).thenReturn(consulta);
        when(consultaService.cancelar(anyLong())).thenReturn(consulta);
        when(consultaService.registrarProntuario(anyLong(), any())).thenReturn(consulta);
        when(consultaService.listar(any())).thenReturn(List.of(consulta));
        when(consultaService.buscar(anyLong(), any())).thenReturn(consulta);
        when(pacienteService.cadastrar(any()))
                .thenReturn(new PacienteResponse(5L, "Maria Oliveira", "maria@hospital.com", Perfil.PACIENTE));
    }

    @ParameterizedTest(name = "{2} em {0} {1} -> {3}")
    @DisplayName("Matriz perfil x endpoint")
    @CsvSource({
            // método, caminho,                 perfil,      status esperado
            "POST,  /consultas,                 MEDICO,      201",
            "POST,  /consultas,                 ENFERMEIRO,  201",
            "POST,  /consultas,                 PACIENTE,    403",
            "PUT,   /consultas/1,               MEDICO,      200",
            "PUT,   /consultas/1,               ENFERMEIRO,  200",
            "PUT,   /consultas/1,               PACIENTE,    403",
            "PATCH, /consultas/1/cancelar,      MEDICO,      200",
            "PATCH, /consultas/1/cancelar,      ENFERMEIRO,  200",
            "PATCH, /consultas/1/cancelar,      PACIENTE,    403",
            "PATCH, /consultas/1/prontuario,    MEDICO,      200",
            "PATCH, /consultas/1/prontuario,    ENFERMEIRO,  403",
            "PATCH, /consultas/1/prontuario,    PACIENTE,    403",
            "GET,   /consultas,                 MEDICO,      200",
            "GET,   /consultas,                 ENFERMEIRO,  200",
            "GET,   /consultas,                 PACIENTE,    200",
            "GET,   /consultas/1,               MEDICO,      200",
            "GET,   /consultas/1,               ENFERMEIRO,  200",
            "GET,   /consultas/1,               PACIENTE,    200",
            "POST,  /pacientes,                 MEDICO,      201",
            "POST,  /pacientes,                 ENFERMEIRO,  201",
            "POST,  /pacientes,                 PACIENTE,    403"
    })
    void matrizDeAutorizacao(String metodo, String caminho, Perfil perfil, int statusEsperado) throws Exception {
        mockMvc.perform(requisicao(metodo, caminho).with(token(perfil, 3L)))
                .andExpect(status().is(statusEsperado));
    }

    @ParameterizedTest(name = "{0} {1} sem token -> 401")
    @DisplayName("Sem token, todos os endpoints devolvem 401")
    @CsvSource({
            "POST,  /consultas",
            "PUT,   /consultas/1",
            "PATCH, /consultas/1/cancelar",
            "PATCH, /consultas/1/prontuario",
            "GET,   /consultas",
            "GET,   /consultas/1",
            "POST,  /pacientes"
    })
    void semTokenDevolve401(String metodo, String caminho) throws Exception {
        mockMvc.perform(requisicao(metodo, caminho))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("O 403 por perfil vem em ProblemDetail")
    void forbiddenEmProblemDetail() throws Exception {
        mockMvc.perform(requisicao("PATCH", "/consultas/1/prontuario").with(token(Perfil.ENFERMEIRO, 2L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acesso negado"))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Paciente acessando consulta de outro paciente recebe 403")
    void pacienteNaoVeConsultaDeOutro() throws Exception {
        when(consultaService.buscar(eq(1L), any())).thenThrow(new AccessDeniedException("não é dele"));

        mockMvc.perform(get("/consultas/1").with(token(Perfil.PACIENTE, 4L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acesso negado"));
    }

    @Test
    @DisplayName("O id e o perfil do token chegam ao service (base da regra do paciente)")
    void usuarioDoTokenChegaAoService() throws Exception {
        mockMvc.perform(get("/consultas").with(token(Perfil.PACIENTE, 4L)))
                .andExpect(status().isOk());

        verify(consultaService).listar(new UsuarioLogado(4L, Perfil.PACIENTE));
    }

    @Test
    @DisplayName("Corpo inválido devolve 400 com a lista de campos")
    void corpoInvalidoDevolve400() throws Exception {
        mockMvc.perform(post("/consultas").with(token(Perfil.MEDICO, 1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dataHora\": \"2020-01-01T10:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros.pacienteId").value("O paciente é obrigatório."))
                .andExpect(jsonPath("$.erros.medicoId").value("O médico é obrigatório."))
                .andExpect(jsonPath("$.erros.dataHora").value("A consulta deve ser marcada para uma data futura."));
    }

    /** Monta a requisição com um corpo válido conforme o endpoint. */
    private static MockHttpServletRequestBuilder requisicao(String metodo, String caminho) {
        MockHttpServletRequestBuilder builder = request(HttpMethod.valueOf(metodo), caminho);
        String corpo = null;
        if (caminho.startsWith("/pacientes")) {
            corpo = PACIENTE_JSON;
        } else if (caminho.endsWith("/prontuario")) {
            corpo = PRONTUARIO_JSON;
        } else if (metodo.equals("POST") || metodo.equals("PUT")) {
            corpo = CONSULTA_JSON;
        }
        return corpo == null ? builder : builder.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    /** Simula um JWT válido com os claims que o login emite. */
    private static RequestPostProcessor token(Perfil perfil, Long usuarioId) {
        return jwt()
                .jwt(j -> j.claim("usuarioId", usuarioId).claim("roles", List.of(perfil.name())))
                .authorities(new SimpleGrantedAuthority("ROLE_" + perfil.name()));
    }
}

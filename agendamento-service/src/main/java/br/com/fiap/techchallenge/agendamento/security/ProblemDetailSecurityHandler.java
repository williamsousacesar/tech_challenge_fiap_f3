package br.com.fiap.techchallenge.agendamento.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;
import java.net.URI;

/**
 * Responde 401 e 403 no formato ProblemDetail (RFC 9457, application/problem+json).
 *
 * <p>Esses erros acontecem nos filtros do Spring Security, antes de chegar a um controller,
 * por isso não passam pelo {@code GlobalExceptionHandler}: precisam deste tratamento próprio.
 * As mensagens são genéricas de propósito, para não revelar se o e-mail existe ou qual foi a falha.
 */
public class ProblemDetailSecurityHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final String esquemaWwwAuthenticate;
    private final ObjectMapper objectMapper;

    /**
     * @param esquemaWwwAuthenticate valor do header WWW-Authenticate no 401,
     *                               que diz ao cliente como se autenticar (Basic ou Bearer)
     */
    public ProblemDetailSecurityHandler(String esquemaWwwAuthenticate, ObjectMapper objectMapper) {
        this.esquemaWwwAuthenticate = esquemaWwwAuthenticate;
        this.objectMapper = objectMapper;
    }

    /** 401: não autenticado (sem credenciais, credenciais erradas ou token inválido). */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException exception) throws IOException {
        String detalhe;
        if (exception instanceof BadCredentialsException) {
            detalhe = "E-mail ou senha inválidos.";
        } else if (exception instanceof InvalidBearerTokenException) {
            detalhe = "Token inválido ou expirado.";
        } else {
            detalhe = "É necessário autenticar-se para acessar este recurso.";
        }
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, esquemaWwwAuthenticate);
        escrever(request, response, HttpStatus.UNAUTHORIZED, "Não autenticado", detalhe);
    }

    /** 403: autenticado, mas o perfil não tem permissão para o recurso. */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException exception) throws IOException {
        escrever(request, response, HttpStatus.FORBIDDEN, "Acesso negado",
                "Seu perfil não tem permissão para acessar este recurso.");
    }

    private void escrever(HttpServletRequest request, HttpServletResponse response,
                          HttpStatus status, String titulo, String detalhe) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detalhe);
        problem.setTitle(titulo);
        problem.setInstance(URI.create(request.getRequestURI()));

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}

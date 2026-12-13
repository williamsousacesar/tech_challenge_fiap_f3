package br.com.fiap.techchallenge.agendamento.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Converte exceções lançadas pelos controllers e services em respostas ProblemDetail (RFC 9457).
 *
 * <p>Herda de {@link ResponseEntityExceptionHandler}, que já trata os erros padrão do Spring MVC
 * (JSON inválido, método não suportado, validação etc.) no mesmo formato.
 * Os 401/403 gerados nos filtros de segurança ficam com o {@code ProblemDetailSecurityHandler}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 403 vindo de @PreAuthorize nos métodos (usado a partir da Etapa 4). */
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "Seu perfil não tem permissão para acessar este recurso.");
        problem.setTitle("Acesso negado");
        return problem;
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
                "É necessário autenticar-se para acessar este recurso.");
        problem.setTitle("Não autenticado");
        return problem;
    }

    /** Qualquer erro inesperado: registra no log e responde sem expor detalhes internos. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleInesperado(Exception ex) {
        log.error("Erro inesperado", ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Ocorreu um erro inesperado. Tente novamente mais tarde.");
        problem.setTitle("Erro interno");
        return problem;
    }
}

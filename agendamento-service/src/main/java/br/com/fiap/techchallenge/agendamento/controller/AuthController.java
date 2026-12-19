package br.com.fiap.techchallenge.agendamento.controller;

import br.com.fiap.techchallenge.agendamento.config.OpenApiConfig;
import br.com.fiap.techchallenge.agendamento.dto.TokenResponse;
import br.com.fiap.techchallenge.agendamento.security.JwtService;
import br.com.fiap.techchallenge.agendamento.security.UsuarioAutenticado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login: o cliente envia e-mail e senha por HTTP Basic
 * (header {@code Authorization: Basic base64(email:senha)}) e recebe um JWT.
 *
 * <p>Quando a requisição chega aqui, o Spring Security já validou as credenciais;
 * se estivessem erradas, a resposta 401 teria sido dada antes, no filtro.
 */
@RestController
@RequestMapping("/auth")
@Tag(name = "Autenticação", description = "Login com HTTP Basic que devolve um JWT")
public class AuthController {

    private final JwtService jwtService;

    public AuthController(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    @SecurityRequirement(name = OpenApiConfig.BASIC)
    @Operation(summary = "Login", description = "Envie e-mail e senha por HTTP Basic; a resposta traz o JWT.")
    public TokenResponse login(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        JwtService.TokenGerado token = jwtService.gerarToken(usuario);
        return TokenResponse.bearer(token.valor(), token.expiraEmSegundos());
    }
}

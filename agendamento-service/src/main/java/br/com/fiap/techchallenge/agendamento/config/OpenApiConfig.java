package br.com.fiap.techchallenge.agendamento.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Documentação OpenAPI exibida no Swagger UI (http://localhost:8081/swagger-ui.html).
 *
 * <p>Dois esquemas de segurança: "basicAuth" só para o login e "bearerAuth" (JWT) para o resto.
 * No Swagger, faça o login, copie o accessToken e cole em "Authorize" no campo bearerAuth.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Agendamento Service",
                version = "v1",
                description = "Login, cadastro de pacientes e agendamento de consultas."),
        security = @SecurityRequirement(name = OpenApiConfig.BEARER))
@SecurityScheme(name = OpenApiConfig.BEARER, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
@SecurityScheme(name = OpenApiConfig.BASIC, type = SecuritySchemeType.HTTP, scheme = "basic")
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";
    public static final String BASIC = "basicAuth";
}

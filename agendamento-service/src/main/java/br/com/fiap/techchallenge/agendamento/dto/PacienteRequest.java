package br.com.fiap.techchallenge.agendamento.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Dados para cadastrar um paciente. A senha é gravada apenas como hash BCrypt.
 */
public record PacienteRequest(

        @Schema(description = "Nome completo", example = "Maria Oliveira")
        @NotBlank(message = "O nome é obrigatório.")
        @Size(max = 120, message = "O nome pode ter no máximo 120 caracteres.")
        String nome,

        @Schema(description = "E-mail, usado como login", example = "maria.paciente@hospital.com")
        @NotBlank(message = "O e-mail é obrigatório.")
        @Email(message = "Informe um e-mail válido.")
        @Size(max = 120, message = "O e-mail pode ter no máximo 120 caracteres.")
        String email,

        @Schema(description = "Senha de acesso (mínimo 6 caracteres)", example = "paciente123")
        @NotBlank(message = "A senha é obrigatória.")
        @Size(min = 6, max = 72, message = "A senha deve ter entre 6 e 72 caracteres.")
        String senha
) {
}

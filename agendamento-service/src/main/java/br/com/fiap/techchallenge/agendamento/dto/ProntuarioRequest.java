package br.com.fiap.techchallenge.agendamento.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Anotações clínicas da consulta (somente o médico pode registrar).
 */
public record ProntuarioRequest(

        @Schema(description = "Texto do prontuário", example = "Paciente relata dor de cabeça há 3 dias. Prescrito analgésico.")
        @NotBlank(message = "O prontuário não pode ficar em branco.")
        @Size(max = 5000, message = "O prontuário pode ter no máximo 5000 caracteres.")
        String prontuario
) {
}

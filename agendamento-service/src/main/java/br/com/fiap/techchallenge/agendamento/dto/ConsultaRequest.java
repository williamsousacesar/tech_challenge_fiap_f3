package br.com.fiap.techchallenge.agendamento.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Dados para criar (POST) ou alterar (PUT) uma consulta.
 */
public record ConsultaRequest(

        @Schema(description = "Id do paciente", example = "3")
        @NotNull(message = "O paciente é obrigatório.")
        Long pacienteId,

        @Schema(description = "Id do médico", example = "1")
        @NotNull(message = "O médico é obrigatório.")
        Long medicoId,

        @Schema(description = "Data e hora da consulta (futura)", example = "2027-01-15T14:30:00")
        @NotNull(message = "A data e hora são obrigatórias.")
        @Future(message = "A consulta deve ser marcada para uma data futura.")
        LocalDateTime dataHora,

        @Schema(description = "Motivo da consulta", example = "Consulta de rotina")
        @Size(max = 500, message = "O motivo pode ter no máximo 500 caracteres.")
        String motivo
) {
}

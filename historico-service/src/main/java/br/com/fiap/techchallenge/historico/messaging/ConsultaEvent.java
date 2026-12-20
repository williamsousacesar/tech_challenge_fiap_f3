package br.com.fiap.techchallenge.historico.messaging;

import br.com.fiap.techchallenge.historico.model.StatusConsulta;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento de consulta recebido do agendamento-service (JSON).
 *
 * <p>Cópia do contrato com os campos que o histórico usa. Diferente da notificação, o histórico
 * recebe o {@code prontuario}, preenchido somente nos eventos {@code PRONTUARIO_ATUALIZADO}.
 * Campos extras no JSON são ignorados pelo Jackson.
 */
public record ConsultaEvent(
        UUID eventId,
        TipoEventoConsulta tipo,
        Long consultaId,
        Long versao,
        Long pacienteId,
        String pacienteNome,
        Long medicoId,
        String medicoNome,
        LocalDateTime dataHora,
        StatusConsulta status,
        String prontuario,
        Instant ocorridoEm
) {
}

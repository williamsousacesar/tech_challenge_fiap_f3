package br.com.fiap.techchallenge.notificacao.messaging;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento de consulta recebido do agendamento-service (JSON).
 *
 * <p>É uma cópia do contrato, só com os campos que a notificação usa. O campo {@code prontuario}
 * ficou de fora de propósito: este serviço não precisa de dado clínico (LGPD). Campos extras no JSON
 * são ignorados pelo Jackson, então o agendamento pode evoluir o evento sem quebrar este consumidor.
 */
public record ConsultaEvent(
        UUID eventId,
        TipoEventoConsulta tipo,
        Long consultaId,
        Long versao,
        Long pacienteId,
        String pacienteNome,
        String pacienteEmail,
        Long medicoId,
        String medicoNome,
        LocalDateTime dataHora,
        String status,
        Instant ocorridoEm
) {
}

package br.com.fiap.techchallenge.agendamento.messaging;

import br.com.fiap.techchallenge.agendamento.model.Consulta;
import br.com.fiap.techchallenge.agendamento.model.StatusConsulta;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento publicado no RabbitMQ (em JSON) sempre que uma consulta muda.
 *
 * <p>É o contrato entre o agendamento e os demais serviços: eles nunca leem as tabelas do agendamento,
 * só recebem estes eventos.
 *
 * @param eventId     identificador único do evento; os consumidores usam para ignorar mensagens repetidas
 * @param tipo        o que aconteceu (CRIADA, ATUALIZADA, CANCELADA ou PRONTUARIO_ATUALIZADO)
 * @param consultaId  id da consulta no agendamento
 * @param versao      versão da consulta após a mudança; permite descartar eventos que chegam fora de ordem
 * @param prontuario  preenchido somente no evento PRONTUARIO_ATUALIZADO (dado clínico, LGPD)
 * @param ocorridoEm  instante em que a mudança foi registrada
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
        StatusConsulta status,
        String prontuario,
        Instant ocorridoEm
) {

    public static ConsultaEvent de(Consulta consulta, TipoEventoConsulta tipo) {
        String prontuario = tipo == TipoEventoConsulta.PRONTUARIO_ATUALIZADO ? consulta.getProntuario() : null;
        return new ConsultaEvent(
                UUID.randomUUID(),
                tipo,
                consulta.getId(),
                consulta.getVersao(),
                consulta.getPaciente().getId(),
                consulta.getPaciente().getNome(),
                consulta.getPaciente().getEmail(),
                consulta.getMedico().getId(),
                consulta.getMedico().getNome(),
                consulta.getDataHora(),
                consulta.getStatus(),
                prontuario,
                Instant.now());
    }
}

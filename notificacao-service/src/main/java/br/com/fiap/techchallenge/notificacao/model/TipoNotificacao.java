package br.com.fiap.techchallenge.notificacao.model;

import br.com.fiap.techchallenge.notificacao.messaging.TipoEventoConsulta;

/** Motivo da notificação enviada ao paciente. */
public enum TipoNotificacao {
    /** Aviso imediato: consulta agendada. */
    CRIADA,
    /** Aviso imediato: consulta alterada. */
    ATUALIZADA,
    /** Aviso imediato: consulta cancelada. */
    CANCELADA,
    /** Lembrete automático enviado 24 h antes da consulta. */
    LEMBRETE;

    /** Aviso imediato correspondente ao evento recebido do agendamento. */
    public static TipoNotificacao de(TipoEventoConsulta tipoEvento) {
        return switch (tipoEvento) {
            case CRIADA -> CRIADA;
            case ATUALIZADA -> ATUALIZADA;
            case CANCELADA -> CANCELADA;
            case PRONTUARIO_ATUALIZADO ->
                    throw new IllegalArgumentException("Evento de prontuário não gera notificação");
        };
    }
}

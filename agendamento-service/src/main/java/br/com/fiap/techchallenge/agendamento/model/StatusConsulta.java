package br.com.fiap.techchallenge.agendamento.model;

/**
 * Situação de uma consulta ao longo do seu ciclo de vida.
 */
public enum StatusConsulta {

    /** Consulta marcada, ainda não realizada. */
    AGENDADA,

    /** Consulta já atendida pelo médico. */
    REALIZADA,

    /** Consulta cancelada; não gera mais lembretes. */
    CANCELADA
}

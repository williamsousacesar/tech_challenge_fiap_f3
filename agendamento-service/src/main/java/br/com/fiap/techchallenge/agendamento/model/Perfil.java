package br.com.fiap.techchallenge.agendamento.model;

/**
 * Perfis de acesso do sistema. Cada usuário tem exatamente um perfil.
 */
public enum Perfil {

    /** Visualiza e edita o histórico de consultas (inclusive o prontuário). */
    MEDICO,

    /** Registra e altera consultas e acessa o histórico. */
    ENFERMEIRO,

    /** Visualiza apenas as próprias consultas. */
    PACIENTE
}

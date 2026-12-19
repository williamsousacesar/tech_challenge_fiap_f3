package br.com.fiap.techchallenge.agendamento.messaging;

/**
 * Tipos de evento de consulta e a routing key de cada um.
 *
 * <p>No RabbitMQ, a routing key decide para quais filas a mensagem vai:
 * as filas se ligam à exchange com padrões como {@code consulta.criada} ou {@code consulta.#}.
 */
public enum TipoEventoConsulta {

    CRIADA("consulta.criada"),
    ATUALIZADA("consulta.atualizada"),
    CANCELADA("consulta.cancelada"),

    /** Só este evento leva o prontuário; por isso tem routing key própria e não chega às notificações. */
    PRONTUARIO_ATUALIZADO("consulta.prontuario.atualizado");

    private final String routingKey;

    TipoEventoConsulta(String routingKey) {
        this.routingKey = routingKey;
    }

    public String routingKey() {
        return routingKey;
    }
}

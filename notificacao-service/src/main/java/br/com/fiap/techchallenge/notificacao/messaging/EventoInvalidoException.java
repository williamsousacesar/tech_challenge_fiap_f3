package br.com.fiap.techchallenge.notificacao.messaging;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;

/**
 * Mensagem que nunca vai dar certo (faltam dados obrigatórios). Não adianta tentar de novo:
 * ela é rejeitada na hora e vai para a DLQ.
 */
public class EventoInvalidoException extends AmqpRejectAndDontRequeueException {

    public EventoInvalidoException(String mensagem) {
        super(mensagem);
    }
}

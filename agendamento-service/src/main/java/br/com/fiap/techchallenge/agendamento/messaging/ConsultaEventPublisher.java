package br.com.fiap.techchallenge.agendamento.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Envia o {@link ConsultaEvent} para a exchange e espera a confirmação do broker (publisher confirm).
 *
 * <p>Sem a confirmação, um "envio" poderia se perder sem ninguém saber. Aqui, se o broker não
 * responder com ack dentro do prazo, lança {@link PublicacaoEventoException}.
 */
@Component
public class ConsultaEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ConsultaEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final Duration timeoutConfirmacao;

    public ConsultaEventPublisher(RabbitTemplate rabbitTemplate,
                                  @Value("${eventos.exchange}") String exchange,
                                  @Value("${eventos.confirmacao-timeout}") Duration timeoutConfirmacao) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.timeoutConfirmacao = timeoutConfirmacao;
    }

    public void publicar(ConsultaEvent evento) {
        String routingKey = evento.tipo().routingKey();
        CorrelationData correlacao = new CorrelationData(evento.eventId().toString());

        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, evento, mensagem -> {
                // O eventId também vai no cabeçalho message_id, padrão do AMQP para identificar mensagens.
                mensagem.getMessageProperties().setMessageId(evento.eventId().toString());
                return mensagem;
            }, correlacao);

            CorrelationData.Confirm confirmacao =
                    correlacao.getFuture().get(timeoutConfirmacao.toMillis(), TimeUnit.MILLISECONDS);
            if (!confirmacao.isAck()) {
                throw new PublicacaoEventoException("RabbitMQ recusou o evento " + evento.eventId()
                        + ": " + confirmacao.getReason());
            }
        } catch (AmqpException | ExecutionException | TimeoutException e) {
            throw new PublicacaoEventoException("Falha ao publicar o evento " + evento.eventId(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PublicacaoEventoException("Publicação do evento " + evento.eventId() + " interrompida", e);
        }

        log.info("Evento publicado: tipo={}, consultaId={}, eventId={}",
                evento.tipo(), evento.consultaId(), evento.eventId());
    }
}

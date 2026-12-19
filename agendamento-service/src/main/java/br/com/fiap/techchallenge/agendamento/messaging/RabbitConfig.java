package br.com.fiap.techchallenge.agendamento.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração do RabbitMQ no agendamento-service (lado de quem publica).
 *
 * <p>O agendamento só declara a exchange. As filas são declaradas por quem consome
 * (notificação e histórico), cada uma ligada às routing keys que lhe interessam.
 */
@Configuration
public class RabbitConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitConfig.class);

    /**
     * Exchange do tipo topic: roteia pela routing key, aceitando curingas nas ligações
     * ({@code consulta.*}, {@code consulta.#}). Durável: sobrevive a um restart do RabbitMQ.
     */
    @Bean
    TopicExchange consultasExchange(@Value("${eventos.exchange}") String nome) {
        return ExchangeBuilder.topicExchange(nome).durable(true).build();
    }

    /** Converte os eventos (records Java) para JSON usando o ObjectMapper do Spring (datas em ISO-8601). */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    /**
     * Declara a exchange assim que a aplicação sobe. Sem isso, o Spring só a declararia na primeira
     * publicação, e uma fila não conseguiria se ligar a ela antes do primeiro evento.
     * Se o RabbitMQ estiver fora, apenas avisa: a declaração é refeita automaticamente quando a conexão voltar.
     */
    @Bean
    ApplicationListener<ApplicationReadyEvent> declararExchangeNaSubida(AmqpAdmin amqpAdmin) {
        return evento -> {
            try {
                amqpAdmin.initialize();
            } catch (AmqpException e) {
                log.warn("RabbitMQ indisponível na subida; a exchange será declarada quando a conexão voltar: {}",
                        e.getMessage());
            }
        };
    }

    /**
     * Registra no log as mensagens que o broker aceitou, mas não conseguiu entregar a nenhuma fila
     * (nenhum consumidor ligado àquela routing key). Exige publisher-returns e template.mandatory.
     */
    @Bean
    RabbitTemplateCustomizer avisoDeMensagemSemDestino() {
        return template -> template.setReturnsCallback(retorno -> log.warn(
                "Evento sem fila de destino: routingKey={}, motivo={}",
                retorno.getRoutingKey(), retorno.getReplyText()));
    }
}

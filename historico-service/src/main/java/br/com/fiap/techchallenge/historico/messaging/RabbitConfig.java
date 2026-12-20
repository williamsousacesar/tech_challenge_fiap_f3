package br.com.fiap.techchallenge.historico.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.amqp.RabbitProperties;
import org.springframework.boot.autoconfigure.amqp.RabbitRetryTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.policy.SimpleRetryPolicy;

import java.util.Map;

/**
 * Configuração do RabbitMQ no historico-service (lado de quem consome).
 *
 * <pre>
 * consultas.exchange --consulta.#--&gt; historico.consulta.queue --(falhou 3x)--&gt; historico.consulta.queue.dlq
 * </pre>
 *
 * <p>O padrão {@code consulta.#} recebe todos os eventos, inclusive o de prontuário, que só o histórico usa.
 */
@Configuration
public class RabbitConfig {

    /**
     * Declara exchange, filas e ligação quando a conexão com o RabbitMQ é aberta. A exchange é declarada
     * com as mesmas opções do agendamento, para que este serviço possa subir antes dele.
     */
    @Bean
    Declarables topologiaHistorico(@Value("${eventos.exchange}") String exchange,
                                   @Value("${eventos.fila}") String fila,
                                   @Value("${eventos.dlq}") String dlq,
                                   @Value("${eventos.routing-key}") String routingKey) {
        TopicExchange consultas = ExchangeBuilder.topicExchange(exchange).durable(true).build();
        Queue filaPrincipal = QueueBuilder.durable(fila)
                .deadLetterExchange("")          // exchange padrão: entrega direto na fila de nome igual à routing key
                .deadLetterRoutingKey(dlq)
                .build();
        Queue filaDeErros = QueueBuilder.durable(dlq).build();
        return new Declarables(consultas, filaPrincipal, filaDeErros,
                BindingBuilder.bind(filaPrincipal).to(consultas).with(routingKey));
    }

    /**
     * Converte o JSON recebido para {@link ConsultaEvent} usando o tipo do parâmetro do listener.
     * O cabeçalho {@code __TypeId__} do agendamento aponta para uma classe que não existe aqui e é ignorado.
     */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter conversor = new Jackson2JsonMessageConverter(objectMapper);
        conversor.setAlwaysConvertToInferredType(true);
        return conversor;
    }

    /**
     * Erros que nunca vão se resolver sozinhos (JSON inválido, evento sem dados obrigatórios) não são
     * repetidos e vão direto para a DLQ. Os demais (banco fora, conflito de inserção) são repetidos com backoff.
     */
    @Bean
    RabbitRetryTemplateCustomizer naoRepetirErrosPermanentes(RabbitProperties propriedades) {
        int tentativas = propriedades.getListener().getSimple().getRetry().getMaxAttempts();
        return (alvo, retryTemplate) -> {
            if (alvo == RabbitRetryTemplateCustomizer.Target.LISTENER) {
                retryTemplate.setRetryPolicy(new SimpleRetryPolicy(tentativas, Map.of(
                        MessageConversionException.class, false,
                        AmqpRejectAndDontRequeueException.class, false), true, true));
            }
        };
    }
}

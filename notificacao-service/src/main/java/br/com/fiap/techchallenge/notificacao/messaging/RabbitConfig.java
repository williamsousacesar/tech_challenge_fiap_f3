package br.com.fiap.techchallenge.notificacao.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Configuração do RabbitMQ no notificacao-service (lado de quem consome).
 *
 * <pre>
 * consultas.exchange --consulta.criada------&gt; notificacao.consulta.queue --(falhou 3x)--&gt; notificacao.consulta.queue.dlq
 *                    --consulta.atualizada--&gt;
 *                    --consulta.cancelada---&gt;
 * </pre>
 *
 * <p>A fila principal tem uma <i>dead letter exchange</i>: toda mensagem rejeitada sem reenfileirar
 * é desviada pelo RabbitMQ para a DLQ, onde fica guardada para análise em vez de se perder.
 */
@Configuration
public class RabbitConfig {

    /**
     * Declara exchange, filas e ligações quando a conexão com o RabbitMQ é aberta.
     * A exchange também é declarada aqui (com as mesmas opções do agendamento) para que
     * este serviço possa subir antes do agendamento.
     */
    @Bean
    Declarables topologiaNotificacao(@Value("${eventos.exchange}") String exchange,
                                     @Value("${eventos.fila}") String fila,
                                     @Value("${eventos.dlq}") String dlq,
                                     @Value("${eventos.routing-keys}") List<String> routingKeys) {
        TopicExchange consultas = ExchangeBuilder.topicExchange(exchange).durable(true).build();

        Queue filaPrincipal = QueueBuilder.durable(fila)
                .deadLetterExchange("")          // exchange padrão: entrega direto na fila de nome igual à routing key
                .deadLetterRoutingKey(dlq)
                .build();
        Queue filaDeErros = QueueBuilder.durable(dlq).build();

        List<Declarable> declaracoes = new ArrayList<>();
        declaracoes.add(consultas);
        declaracoes.add(filaPrincipal);
        declaracoes.add(filaDeErros);
        for (String routingKey : routingKeys) {
            Binding ligacao = BindingBuilder.bind(filaPrincipal).to(consultas).with(routingKey);
            declaracoes.add(ligacao);
        }
        return new Declarables(declaracoes);
    }

    /**
     * Converte o JSON recebido para {@link ConsultaEvent}.
     *
     * <p>O agendamento grava no cabeçalho {@code __TypeId__} o nome da classe dele
     * ({@code br.com.fiap.techchallenge.agendamento.messaging.ConsultaEvent}), que não existe aqui.
     * Por isso o conversor usa sempre o tipo do parâmetro do listener, ignorando o cabeçalho.
     */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter conversor = new Jackson2JsonMessageConverter(objectMapper);
        conversor.setAlwaysConvertToInferredType(true);
        return conversor;
    }

    /**
     * Ajusta o retry do listener (configurado em spring.rabbitmq.listener.simple.retry):
     * erros que nunca vão se resolver sozinhos (JSON inválido, evento sem dados obrigatórios)
     * não são repetidos e vão direto para a DLQ. Os demais (banco ou SMTP fora) são repetidos com backoff.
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

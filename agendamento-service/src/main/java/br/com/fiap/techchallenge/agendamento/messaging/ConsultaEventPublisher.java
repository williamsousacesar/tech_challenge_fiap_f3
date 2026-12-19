package br.com.fiap.techchallenge.agendamento.messaging;

import br.com.fiap.techchallenge.agendamento.service.EventoPendenteService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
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
 * <p>Resiliência (Resilience4j), aplicada de fora para dentro:
 * <ol>
 *   <li><b>Retry</b>: se o envio falhar, tenta de novo algumas vezes (falhas passageiras).</li>
 *   <li><b>Circuit Breaker</b>: com muitas falhas seguidas, o circuito "abre" e as próximas chamadas
 *       nem tentam o RabbitMQ por um tempo, poupando a aplicação de esperar por um broker fora do ar.</li>
 *   <li><b>Fallback</b>: se ainda assim não deu, o evento é guardado em {@code evento_pendente}
 *       para o {@code ReenvioEventosJob} reenviar depois. Nenhum evento se perde.</li>
 * </ol>
 */
@Component
public class ConsultaEventPublisher {

    /** Nome das instâncias de retry e circuit breaker no application.yml. */
    public static final String RABBITMQ = "rabbitmq";

    private static final Logger log = LoggerFactory.getLogger(ConsultaEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final EventoPendenteService pendentes;
    private final String exchange;
    private final Duration timeoutConfirmacao;

    public ConsultaEventPublisher(RabbitTemplate rabbitTemplate,
                                  EventoPendenteService pendentes,
                                  @Value("${eventos.exchange}") String exchange,
                                  @Value("${eventos.confirmacao-timeout}") Duration timeoutConfirmacao) {
        this.rabbitTemplate = rabbitTemplate;
        this.pendentes = pendentes;
        this.exchange = exchange;
        this.timeoutConfirmacao = timeoutConfirmacao;
    }

    /** Publica um evento novo. Se não conseguir, guarda como pendente (nunca lança exceção por falha do broker). */
    @Retry(name = RABBITMQ, fallbackMethod = "guardarComoPendente")
    @CircuitBreaker(name = RABBITMQ)
    public void publicar(ConsultaEvent evento) {
        enviar(evento);
    }

    /**
     * Reenvia um evento pendente (usado pelo job). Passa pelo circuit breaker, mas não tem retry nem fallback:
     * se falhar, a exceção volta para o job, que mantém o evento na tabela.
     */
    @CircuitBreaker(name = RABBITMQ)
    public void reenviar(ConsultaEvent evento) {
        enviar(evento);
    }

    /** Fallback do {@link #publicar}: chamado pelo Resilience4j quando as tentativas se esgotam ou o circuito está aberto. */
    private void guardarComoPendente(ConsultaEvent evento, Throwable erro) {
        log.warn("Evento guardado para reenvio: tipo={}, consultaId={}, eventId={}, motivo={}",
                evento.tipo(), evento.consultaId(), evento.eventId(), erro.toString());
        pendentes.guardar(evento, erro.toString());
    }

    private void enviar(ConsultaEvent evento) {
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

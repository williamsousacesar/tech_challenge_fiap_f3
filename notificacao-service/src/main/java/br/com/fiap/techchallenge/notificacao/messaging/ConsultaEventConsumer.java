package br.com.fiap.techchallenge.notificacao.messaging;

import br.com.fiap.techchallenge.notificacao.service.NotificacaoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * Consome os eventos de consulta da fila {@code notificacao.consulta.queue}.
 *
 * <p>O RabbitMQ garante entrega "pelo menos uma vez": a mesma mensagem pode chegar repetida
 * (por exemplo, quando o agendamento reenvia um evento pendente). Por isso o processamento é
 * idempotente pelo {@code eventId}.
 *
 * <p>O que acontece em cada caso:
 * <ul>
 *   <li>sucesso ou evento repetido: a mensagem é confirmada (ack) e sai da fila;</li>
 *   <li>falha passageira (banco ou SMTP fora): até 3 tentativas com backoff; se todas falharem, vai para a DLQ;</li>
 *   <li>mensagem inválida (JSON quebrado ou sem dados obrigatórios): vai direto para a DLQ.</li>
 * </ul>
 */
@Component
public class ConsultaEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(ConsultaEventConsumer.class);

    private final NotificacaoService notificacaoService;

    public ConsultaEventConsumer(NotificacaoService notificacaoService) {
        this.notificacaoService = notificacaoService;
    }

    @RabbitListener(queues = "${eventos.fila}")
    public void receber(ConsultaEvent evento) {
        validar(evento);
        try {
            notificacaoService.processar(evento);
        } catch (DataIntegrityViolationException e) {
            if (!notificacaoService.jaProcessado(evento.eventId())) {
                throw e; // outro problema de dados, não é repetição
            }
            // Duas cópias do mesmo evento processadas ao mesmo tempo: a restrição única barrou a segunda.
            log.info("Evento {} já processado por outra entrega; mensagem repetida ignorada", evento.eventId());
        }
    }

    private static void validar(ConsultaEvent evento) {
        if (evento == null || evento.eventId() == null || evento.tipo() == null || evento.consultaId() == null
                || evento.pacienteId() == null || evento.pacienteEmail() == null || evento.pacienteEmail().isBlank()
                || evento.dataHora() == null) {
            throw new EventoInvalidoException("Evento de consulta sem dados obrigatórios: " + evento);
        }
    }
}

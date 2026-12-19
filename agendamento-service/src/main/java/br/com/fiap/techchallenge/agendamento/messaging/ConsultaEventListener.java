package br.com.fiap.techchallenge.agendamento.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Recebe o {@link ConsultaEvent} registrado pelo service e só o envia ao RabbitMQ
 * <b>depois que a transação do banco foi confirmada</b> (AFTER_COMMIT).
 *
 * <p>Por que esperar o commit? Se o evento saísse antes e a transação desse rollback,
 * os outros serviços seriam avisados de uma consulta que nunca existiu.
 * Com AFTER_COMMIT, rollback significa nenhum evento.
 */
@Component
public class ConsultaEventListener {

    private static final Logger log = LoggerFactory.getLogger(ConsultaEventListener.class);

    private final ConsultaEventPublisher publisher;

    public ConsultaEventListener(ConsultaEventPublisher publisher) {
        this.publisher = publisher;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoConfirmarTransacao(ConsultaEvent evento) {
        try {
            // Se o broker falhar, o próprio publisher guarda o evento como pendente.
            publisher.publicar(evento);
        } catch (RuntimeException e) {
            // Só chega aqui se nem o envio nem a gravação do pendente funcionaram (ex.: banco também fora).
            // A consulta já está gravada; a falha não deve virar erro para quem chamou a API.
            log.error("Evento perdido: tipo={}, consultaId={}, eventId={}",
                    evento.tipo(), evento.consultaId(), evento.eventId(), e);
        }
    }
}

package br.com.fiap.techchallenge.historico.messaging;

import br.com.fiap.techchallenge.historico.service.ProjecaoService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consome os eventos de consulta da fila {@code historico.consulta.queue} e os projeta no histórico.
 *
 * <p>É idempotente: a mesma mensagem recebida de novo tem a mesma versão e não altera nada
 * (veja a regra de ordem em {@link ProjecaoService}).
 *
 * <ul>
 *   <li>sucesso, evento repetido ou atrasado: a mensagem é confirmada (ack) e sai da fila;</li>
 *   <li>falha passageira (banco fora): até 3 tentativas com backoff; se todas falharem, vai para a DLQ;</li>
 *   <li>mensagem inválida (JSON quebrado ou sem dados obrigatórios): vai direto para a DLQ.</li>
 * </ul>
 */
@Component
public class ConsultaEventConsumer {

    private final ProjecaoService projecaoService;

    public ConsultaEventConsumer(ProjecaoService projecaoService) {
        this.projecaoService = projecaoService;
    }

    @RabbitListener(queues = "${eventos.fila}")
    public void receber(ConsultaEvent evento) {
        validar(evento);
        projecaoService.aplicar(evento);
    }

    private static void validar(ConsultaEvent evento) {
        if (evento == null || evento.eventId() == null || evento.tipo() == null || evento.consultaId() == null
                || evento.versao() == null || evento.pacienteId() == null || evento.pacienteNome() == null
                || evento.medicoId() == null || evento.medicoNome() == null || evento.dataHora() == null
                || evento.status() == null) {
            throw new EventoInvalidoException("Evento de consulta sem dados obrigatórios: " + evento);
        }
    }
}

package br.com.fiap.techchallenge.agendamento.service;

import br.com.fiap.techchallenge.agendamento.messaging.ConsultaEventPublisher;
import br.com.fiap.techchallenge.agendamento.messaging.PublicacaoEventoException;
import br.com.fiap.techchallenge.agendamento.model.EventoPendente;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Tarefa agendada que reenvia os eventos guardados em {@code evento_pendente}.
 *
 * <p>Reenvia do mais antigo para o mais novo e apaga cada um assim que o RabbitMQ confirma.
 * Na primeira falha, para e espera a próxima execução: se o broker continua fora, não adianta
 * tentar o resto do lote agora.
 */
@Component
public class ReenvioEventosJob {

    private static final Logger log = LoggerFactory.getLogger(ReenvioEventosJob.class);

    private final EventoPendenteService pendentes;
    private final ConsultaEventPublisher publisher;
    private final int tamanhoLote;

    public ReenvioEventosJob(EventoPendenteService pendentes, ConsultaEventPublisher publisher,
                             @Value("${eventos.reenvio.lote}") int tamanhoLote) {
        this.pendentes = pendentes;
        this.publisher = publisher;
        this.tamanhoLote = tamanhoLote;
    }

    @Scheduled(fixedDelayString = "${eventos.reenvio.intervalo}", initialDelayString = "${eventos.reenvio.intervalo}")
    public void reenviarPendentes() {
        List<EventoPendente> lote = pendentes.proximoLote(tamanhoLote);
        if (lote.isEmpty()) {
            return;
        }

        int reenviados = 0;
        for (EventoPendente pendente : lote) {
            try {
                publisher.reenviar(pendentes.paraEvento(pendente));
                pendentes.remover(pendente.getId());
                reenviados++;
            } catch (CallNotPermittedException e) {
                log.info("Circuito do RabbitMQ aberto; {} evento(s) pendente(s) aguardam a próxima tentativa",
                        lote.size() - reenviados);
                break;
            } catch (PublicacaoEventoException e) {
                pendentes.registrarFalha(pendente.getId(), e.toString());
                log.warn("Reenvio falhou; {} evento(s) pendente(s) aguardam a próxima tentativa",
                        lote.size() - reenviados);
                break;
            }
        }

        if (reenviados > 0) {
            log.info("{} evento(s) pendente(s) reenviado(s) ao RabbitMQ", reenviados);
        }
    }
}

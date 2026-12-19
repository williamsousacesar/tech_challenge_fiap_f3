package br.com.fiap.techchallenge.notificacao.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Job que envia os lembretes das consultas das próximas 24 h que ainda não foram lembradas.
 *
 * <p>Roda conforme o cron de {@code lembretes.cron} (padrão: a cada 5 minutos). Cada lembrete é enviado
 * na própria transação: a falha de um não impede o envio dos outros, e o que falhou é tentado de novo
 * na próxima execução.
 */
@Component
public class LembreteScheduler {

    private static final Logger log = LoggerFactory.getLogger(LembreteScheduler.class);

    private final LembreteService lembreteService;
    private final Duration antecedencia;

    public LembreteScheduler(LembreteService lembreteService,
                             @Value("${lembretes.antecedencia}") Duration antecedencia) {
        this.lembreteService = lembreteService;
        this.antecedencia = antecedencia;
    }

    @Scheduled(cron = "${lembretes.cron}", zone = "${lembretes.zona}")
    public void enviarLembretes() {
        List<Long> pendentes = lembreteService.pendentesNaJanela(antecedencia);
        if (pendentes.isEmpty()) {
            return;
        }
        int enviados = 0;
        for (Long id : pendentes) {
            try {
                if (lembreteService.enviar(id)) {
                    enviados++;
                }
            } catch (RuntimeException e) {
                log.warn("Falha ao enviar o lembrete {}; nova tentativa na próxima execução: {}", id, e.toString());
            }
        }
        log.info("{} de {} lembrete(s) enviado(s)", enviados, pendentes.size());
    }
}

package br.com.fiap.techchallenge.notificacao.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

/** Relógio do serviço e ativação dos jobs agendados. */
@Configuration
public class SchedulingConfig {

    /**
     * Relógio no fuso do hospital. As datas das consultas chegam sem fuso (horário local do hospital);
     * fixar a zona evita que um container em UTC calcule a janela de 24 h com 3 h de diferença.
     */
    @Bean
    Clock clock(@Value("${lembretes.zona}") String zona) {
        return Clock.system(ZoneId.of(zona));
    }

    /** Liga o @Scheduled. Os testes desligam com notificacao.jobs.enabled=false e chamam o job quando querem. */
    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(name = "notificacao.jobs.enabled", havingValue = "true", matchIfMissing = true)
    static class Agendamento {
    }
}

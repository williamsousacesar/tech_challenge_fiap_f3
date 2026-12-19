package br.com.fiap.techchallenge.agendamento.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Ativa as tarefas agendadas ({@code @Scheduled}), como o reenvio de eventos pendentes.
 * Pode ser desligado com {@code agendamento.jobs.enabled=false} (útil em testes).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "agendamento.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}

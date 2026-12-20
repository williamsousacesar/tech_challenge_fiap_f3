package br.com.fiap.techchallenge.historico.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /** Relógio injetável: em produção é o do sistema; nos testes pode ser fixado. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}

package br.com.fiap.techchallenge.historico;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Serviço de histórico: projeta os eventos de consulta publicados pelo agendamento-service
 * em uma base própria, otimizada para leitura.
 */
@SpringBootApplication
public class HistoricoApplication {

    public static void main(String[] args) {
        SpringApplication.run(HistoricoApplication.class, args);
    }
}

package br.com.fiap.techchallenge.notificacao;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Serviço de notificações: consome os eventos de consulta publicados pelo agendamento-service
 * e avisa o paciente por e-mail.
 */
@SpringBootApplication
public class NotificacaoApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificacaoApplication.class, args);
    }
}

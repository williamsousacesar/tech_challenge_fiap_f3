package br.com.fiap.techchallenge.notificacao.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Textos padronizados dos e-mails enviados ao paciente. */
final class MensagemEmail {

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    private MensagemEmail() {
    }

    /** Ex.: 10/03/2027 às 14:30 */
    static String dataHora(LocalDateTime dataHora) {
        return dataHora.format(DATA_HORA);
    }

    /** Corpo do e-mail: saudação, o texto principal e a despedida. */
    static String corpo(String nomePaciente, String texto) {
        return """
                Olá, %s!

                %s

                Em caso de dúvida, entre em contato com o hospital.""".formatted(nomePaciente, texto);
    }
}

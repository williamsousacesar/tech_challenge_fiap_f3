package br.com.fiap.techchallenge.agendamento.messaging;

/**
 * O evento não foi confirmado pelo RabbitMQ (broker fora do ar, recusa ou tempo esgotado).
 */
public class PublicacaoEventoException extends RuntimeException {

    public PublicacaoEventoException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }

    public PublicacaoEventoException(String mensagem) {
        super(mensagem);
    }
}

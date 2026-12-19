package br.com.fiap.techchallenge.agendamento.exception;

/**
 * Conflito com o estado atual dos dados (e-mail já cadastrado, horário já ocupado). Vira HTTP 409.
 */
public class ConflitoException extends RuntimeException {

    public ConflitoException(String mensagem) {
        super(mensagem);
    }
}

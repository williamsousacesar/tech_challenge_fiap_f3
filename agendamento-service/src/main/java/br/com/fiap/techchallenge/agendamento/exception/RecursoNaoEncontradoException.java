package br.com.fiap.techchallenge.agendamento.exception;

/** O recurso pedido não existe. Vira HTTP 404. */
public class RecursoNaoEncontradoException extends RuntimeException {

    public RecursoNaoEncontradoException(String mensagem) {
        super(mensagem);
    }
}

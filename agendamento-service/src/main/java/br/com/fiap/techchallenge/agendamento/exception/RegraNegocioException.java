package br.com.fiap.techchallenge.agendamento.exception;

/**
 * A requisição está bem formada, mas viola uma regra de negócio
 * (por exemplo, editar uma consulta cancelada). Vira HTTP 422.
 */
public class RegraNegocioException extends RuntimeException {

    public RegraNegocioException(String mensagem) {
        super(mensagem);
    }
}

package br.com.fiap.techchallenge.agendamento.dto;

/**
 * Resposta do login.
 *
 * @param accessToken JWT a ser enviado nas próximas requisições no header Authorization
 * @param tokenType   sempre "Bearer"
 * @param expiresIn   validade do token em segundos
 */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {

    public static TokenResponse bearer(String accessToken, long expiresIn) {
        return new TokenResponse(accessToken, "Bearer", expiresIn);
    }
}

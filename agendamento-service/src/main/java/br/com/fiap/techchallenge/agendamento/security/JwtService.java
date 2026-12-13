package br.com.fiap.techchallenge.agendamento.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Emite o JWT do usuário autenticado, assinado com RS256 (chave privada RSA).
 *
 * <p>Claims do token:
 * <ul>
 *   <li>{@code iss}: quem emitiu (agendamento-service)</li>
 *   <li>{@code sub}: e-mail do usuário</li>
 *   <li>{@code usuarioId}: id do usuário, usado para o paciente ver só os próprios dados</li>
 *   <li>{@code roles}: perfis, usados no controle de acesso</li>
 *   <li>{@code iat} e {@code exp}: emissão e expiração</li>
 * </ul>
 */
@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final String issuer;
    private final Duration expiracao;

    public JwtService(JwtEncoder jwtEncoder,
                      @Value("${jwt.issuer}") String issuer,
                      @Value("${jwt.expiration}") Duration expiracao) {
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
        this.expiracao = expiracao;
    }

    public TokenGerado gerarToken(UsuarioAutenticado usuario) {
        Instant agora = Instant.now();
        Instant expiraEm = agora.plus(expiracao);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(usuario.getUsername())
                .issuedAt(agora)
                .expiresAt(expiraEm)
                .claim(SecurityConfig.CLAIM_USUARIO_ID, usuario.getId())
                .claim(SecurityConfig.CLAIM_ROLES, List.of(usuario.getPerfil().name()))
                .build();

        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenGerado(token, expiracao.toSeconds());
    }

    /** Token assinado e a validade em segundos. */
    public record TokenGerado(String valor, long expiraEmSegundos) {
    }
}

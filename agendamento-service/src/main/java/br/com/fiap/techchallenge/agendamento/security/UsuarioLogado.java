package br.com.fiap.techchallenge.agendamento.security;

import br.com.fiap.techchallenge.agendamento.model.Perfil;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

/**
 * Quem está fazendo a requisição, lido dos claims do JWT (sem consultar o banco).
 *
 * @param id     claim usuarioId
 * @param perfil primeiro valor do claim roles
 */
public record UsuarioLogado(Long id, Perfil perfil) {

    public static UsuarioLogado de(Jwt jwt) {
        Number id = jwt.getClaim(SecurityConfig.CLAIM_USUARIO_ID);
        List<String> roles = jwt.getClaimAsStringList(SecurityConfig.CLAIM_ROLES);
        if (id == null || roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("Token sem os claims usuarioId e roles");
        }
        return new UsuarioLogado(id.longValue(), Perfil.valueOf(roles.getFirst()));
    }

    public boolean isPaciente() {
        return perfil == Perfil.PACIENTE;
    }
}

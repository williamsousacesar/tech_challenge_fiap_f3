package br.com.fiap.techchallenge.agendamento.repository;

import br.com.fiap.techchallenge.agendamento.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    /** Usado no login: o e-mail é o nome de usuário. */
    Optional<Usuario> findByEmail(String email);

    /** Usado no cadastro de pacientes para impedir e-mail repetido. */
    boolean existsByEmail(String email);
}

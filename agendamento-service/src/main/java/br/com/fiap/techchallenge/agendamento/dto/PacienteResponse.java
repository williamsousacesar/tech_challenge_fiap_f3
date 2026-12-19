package br.com.fiap.techchallenge.agendamento.dto;

import br.com.fiap.techchallenge.agendamento.model.Perfil;
import br.com.fiap.techchallenge.agendamento.model.Usuario;

/**
 * Paciente cadastrado (sem a senha).
 */
public record PacienteResponse(Long id, String nome, String email, Perfil perfil) {

    public static PacienteResponse de(Usuario usuario) {
        return new PacienteResponse(usuario.getId(), usuario.getNome(), usuario.getEmail(), usuario.getPerfil());
    }
}

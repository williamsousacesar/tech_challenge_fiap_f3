package br.com.fiap.techchallenge.agendamento.service;

import br.com.fiap.techchallenge.agendamento.dto.PacienteRequest;
import br.com.fiap.techchallenge.agendamento.dto.PacienteResponse;
import br.com.fiap.techchallenge.agendamento.exception.ConflitoException;
import br.com.fiap.techchallenge.agendamento.model.Perfil;
import br.com.fiap.techchallenge.agendamento.model.Usuario;
import br.com.fiap.techchallenge.agendamento.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Cadastro de pacientes (feito por médicos e enfermeiros).
 */
@Service
public class PacienteService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    public PacienteService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public PacienteResponse cadastrar(PacienteRequest request) {
        // E-mail é o login: guardado sem espaços e em minúsculas para não haver duplicidade disfarçada.
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (usuarioRepository.existsByEmail(email)) {
            throw new ConflitoException("Já existe um usuário cadastrado com esse e-mail.");
        }

        Usuario paciente = new Usuario(request.nome().trim(), email,
                passwordEncoder.encode(request.senha()), Perfil.PACIENTE);
        return PacienteResponse.de(usuarioRepository.save(paciente));
    }
}

package br.com.fiap.techchallenge.agendamento.service;

import br.com.fiap.techchallenge.agendamento.dto.PacienteRequest;
import br.com.fiap.techchallenge.agendamento.dto.PacienteResponse;
import br.com.fiap.techchallenge.agendamento.exception.ConflitoException;
import br.com.fiap.techchallenge.agendamento.model.Perfil;
import br.com.fiap.techchallenge.agendamento.model.Usuario;
import br.com.fiap.techchallenge.agendamento.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PacienteServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private PacienteService service;

    @BeforeEach
    void criarService() {
        service = new PacienteService(usuarioRepository, passwordEncoder);
    }

    @Test
    @DisplayName("Cadastra paciente com perfil PACIENTE, e-mail normalizado e senha em BCrypt")
    void cadastraPaciente() {
        when(usuarioRepository.existsByEmail("maria@hospital.com")).thenReturn(false);
        when(usuarioRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PacienteResponse resposta = service.cadastrar(
                new PacienteRequest(" Maria Oliveira ", " Maria@Hospital.com ", "segredo123"));

        ArgumentCaptor<Usuario> salvo = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(salvo.capture());

        assertThat(resposta.perfil()).isEqualTo(Perfil.PACIENTE);
        assertThat(resposta.email()).isEqualTo("maria@hospital.com");
        assertThat(resposta.nome()).isEqualTo("Maria Oliveira");
        assertThat(salvo.getValue().getSenha()).isNotEqualTo("segredo123").startsWith("$2a$");
        assertThat(passwordEncoder.matches("segredo123", salvo.getValue().getSenha())).isTrue();
    }

    @Test
    @DisplayName("E-mail já cadastrado devolve conflito (409) e não salva")
    void emailRepetido() {
        when(usuarioRepository.existsByEmail("ana.paciente@hospital.com")).thenReturn(true);

        assertThatThrownBy(() -> service.cadastrar(
                new PacienteRequest("Ana", "ana.paciente@hospital.com", "segredo123")))
                .isInstanceOf(ConflitoException.class);
        verify(usuarioRepository, never()).save(any());
    }
}

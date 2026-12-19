package br.com.fiap.techchallenge.agendamento.service;

import br.com.fiap.techchallenge.agendamento.dto.ConsultaRequest;
import br.com.fiap.techchallenge.agendamento.dto.ConsultaResponse;
import br.com.fiap.techchallenge.agendamento.dto.ProntuarioRequest;
import br.com.fiap.techchallenge.agendamento.exception.ConflitoException;
import br.com.fiap.techchallenge.agendamento.exception.RecursoNaoEncontradoException;
import br.com.fiap.techchallenge.agendamento.exception.RegraNegocioException;
import br.com.fiap.techchallenge.agendamento.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.agendamento.messaging.TipoEventoConsulta;
import br.com.fiap.techchallenge.agendamento.model.Consulta;
import br.com.fiap.techchallenge.agendamento.model.Perfil;
import br.com.fiap.techchallenge.agendamento.model.StatusConsulta;
import br.com.fiap.techchallenge.agendamento.model.Usuario;
import br.com.fiap.techchallenge.agendamento.repository.ConsultaRepository;
import br.com.fiap.techchallenge.agendamento.repository.UsuarioRepository;
import br.com.fiap.techchallenge.agendamento.security.UsuarioLogado;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regras de negócio do {@link ConsultaService}, com os repositórios simulados (sem banco).
 */
@ExtendWith(MockitoExtension.class)
class ConsultaServiceTest {

    private static final LocalDateTime DATA_FUTURA = LocalDateTime.now().plusDays(3).withNano(0);

    @Mock
    private ConsultaRepository consultaRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private ApplicationEventPublisher eventos;

    @InjectMocks
    private ConsultaService service;

    private Usuario medico;
    private Usuario enfermeiro;
    private Usuario ana;
    private Usuario joao;

    @BeforeEach
    void criarUsuarios() {
        medico = usuario(1L, "Dra. Carla Mendes", Perfil.MEDICO);
        enfermeiro = usuario(2L, "Enf. Bruno Lima", Perfil.ENFERMEIRO);
        ana = usuario(3L, "Ana Souza", Perfil.PACIENTE);
        joao = usuario(4L, "João Pereira", Perfil.PACIENTE);

        lenient().when(usuarioRepository.findById(1L)).thenReturn(Optional.of(medico));
        lenient().when(usuarioRepository.findById(2L)).thenReturn(Optional.of(enfermeiro));
        lenient().when(usuarioRepository.findById(3L)).thenReturn(Optional.of(ana));
        lenient().when(usuarioRepository.findById(4L)).thenReturn(Optional.of(joao));
        lenient().when(consultaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(consultaRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("Cria a consulta como AGENDADA quando paciente, médico e horário são válidos")
    void criaConsulta() {
        ConsultaResponse resposta = service.criar(new ConsultaRequest(3L, 1L, DATA_FUTURA, "Rotina"));

        assertThat(resposta.status()).isEqualTo(StatusConsulta.AGENDADA);
        assertThat(resposta.paciente().nome()).isEqualTo("Ana Souza");
        assertThat(resposta.medico().nome()).isEqualTo("Dra. Carla Mendes");
    }

    @Test
    @DisplayName("Recusa médico que não tem o perfil MEDICO")
    void recusaMedicoSemPerfilMedico() {
        assertThatThrownBy(() -> service.criar(new ConsultaRequest(3L, 2L, DATA_FUTURA, null)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O usuário 2 não é um médico.");
    }

    @Test
    @DisplayName("Recusa paciente que não tem o perfil PACIENTE")
    void recusaPacienteSemPerfilPaciente() {
        assertThatThrownBy(() -> service.criar(new ConsultaRequest(1L, 1L, DATA_FUTURA, null)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O usuário 1 não é um paciente.");
    }

    @Test
    @DisplayName("Recusa paciente inexistente")
    void recusaPacienteInexistente() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.criar(new ConsultaRequest(99L, 1L, DATA_FUTURA, null)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("O paciente 99 não existe.");
    }

    @Test
    @DisplayName("Recusa horário já ocupado pelo médico (409)")
    void recusaConflitoDeHorario() {
        when(consultaRepository.existeConflitoDeHorario(1L, DATA_FUTURA, null)).thenReturn(true);

        assertThatThrownBy(() -> service.criar(new ConsultaRequest(3L, 1L, DATA_FUTURA, null)))
                .isInstanceOf(ConflitoException.class);
        verify(consultaRepository, never()).saveAndFlush(any());
        verify(eventos, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("Criar, alterar, cancelar e registrar prontuário registram o evento de cada tipo")
    void registraEventoDeCadaTipo() {
        Consulta consulta = consulta(10L, ana, StatusConsulta.AGENDADA);
        when(consultaRepository.findWithPessoasById(10L)).thenReturn(Optional.of(consulta));

        service.criar(new ConsultaRequest(3L, 1L, DATA_FUTURA, "Rotina"));
        service.atualizar(10L, new ConsultaRequest(3L, 1L, DATA_FUTURA, "Retorno"));
        service.registrarProntuario(10L, new ProntuarioRequest("Pressão normal."));
        service.cancelar(10L);

        ArgumentCaptor<ConsultaEvent> captor = ArgumentCaptor.forClass(ConsultaEvent.class);
        verify(eventos, times(4)).publishEvent(captor.capture());
        assertThat(captor.getAllValues()).extracting(ConsultaEvent::tipo).containsExactly(
                TipoEventoConsulta.CRIADA, TipoEventoConsulta.ATUALIZADA,
                TipoEventoConsulta.PRONTUARIO_ATUALIZADO, TipoEventoConsulta.CANCELADA);
    }

    @Test
    @DisplayName("Só o evento de prontuário leva o prontuário (os demais não têm dado clínico)")
    void prontuarioSoNoEventoDedicado() {
        Consulta consulta = consulta(10L, ana, StatusConsulta.AGENDADA);
        consulta.setProntuario("Diagnóstico sigiloso");
        when(consultaRepository.findWithPessoasById(10L)).thenReturn(Optional.of(consulta));

        service.registrarProntuario(10L, new ProntuarioRequest("Diagnóstico sigiloso"));
        service.cancelar(10L);

        ArgumentCaptor<ConsultaEvent> captor = ArgumentCaptor.forClass(ConsultaEvent.class);
        verify(eventos, times(2)).publishEvent(captor.capture());
        assertThat(captor.getAllValues().get(0).prontuario()).isEqualTo("Diagnóstico sigiloso");
        assertThat(captor.getAllValues().get(1).prontuario()).isNull();
        assertThat(captor.getAllValues().get(1).pacienteEmail()).isEqualTo(ana.getEmail());
    }

    @Test
    @DisplayName("Na edição, a própria consulta não conta como conflito")
    void edicaoIgnoraAPropriaConsulta() {
        Consulta consulta = consulta(10L, ana, StatusConsulta.AGENDADA);
        when(consultaRepository.findWithPessoasById(10L)).thenReturn(Optional.of(consulta));

        service.atualizar(10L, new ConsultaRequest(3L, 1L, DATA_FUTURA, "Retorno"));

        verify(consultaRepository).existeConflitoDeHorario(1L, DATA_FUTURA, 10L);
        assertThat(consulta.getMotivo()).isEqualTo("Retorno");
    }

    @Test
    @DisplayName("Não altera consulta cancelada (422)")
    void naoAlteraConsultaCancelada() {
        when(consultaRepository.findWithPessoasById(10L))
                .thenReturn(Optional.of(consulta(10L, ana, StatusConsulta.CANCELADA)));

        assertThatThrownBy(() -> service.atualizar(10L, new ConsultaRequest(3L, 1L, DATA_FUTURA, null)))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    @DisplayName("Cancela consulta agendada e não cancela duas vezes")
    void cancelaUmaVez() {
        Consulta consulta = consulta(10L, ana, StatusConsulta.AGENDADA);
        when(consultaRepository.findWithPessoasById(10L)).thenReturn(Optional.of(consulta));

        assertThat(service.cancelar(10L).status()).isEqualTo(StatusConsulta.CANCELADA);
        assertThatThrownBy(() -> service.cancelar(10L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    @DisplayName("Registra prontuário, mas não em consulta cancelada")
    void registraProntuario() {
        Consulta agendada = consulta(10L, ana, StatusConsulta.AGENDADA);
        Consulta cancelada = consulta(11L, ana, StatusConsulta.CANCELADA);
        when(consultaRepository.findWithPessoasById(10L)).thenReturn(Optional.of(agendada));
        when(consultaRepository.findWithPessoasById(11L)).thenReturn(Optional.of(cancelada));

        assertThat(service.registrarProntuario(10L, new ProntuarioRequest("Tudo bem.")).prontuario())
                .isEqualTo("Tudo bem.");
        assertThatThrownBy(() -> service.registrarProntuario(11L, new ProntuarioRequest("x")))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    @DisplayName("Consulta inexistente devolve 404")
    void consultaInexistente() {
        when(consultaRepository.findWithPessoasById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancelar(99L)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    @DisplayName("Paciente lista só as próprias consultas")
    void pacienteListaSoAsProprias() {
        when(consultaRepository.findByPacienteIdOrderByDataHoraDesc(3L))
                .thenReturn(List.of(consulta(10L, ana, StatusConsulta.AGENDADA)));

        List<ConsultaResponse> lista = service.listar(new UsuarioLogado(3L, Perfil.PACIENTE));

        assertThat(lista).extracting(c -> c.paciente().id()).containsOnly(3L);
        verify(consultaRepository, never()).findAllByOrderByDataHoraDesc();
    }

    @Test
    @DisplayName("Médico e enfermeiro listam todas as consultas")
    void profissionaisListamTodas() {
        when(consultaRepository.findAllByOrderByDataHoraDesc()).thenReturn(List.of(
                consulta(10L, ana, StatusConsulta.AGENDADA), consulta(11L, joao, StatusConsulta.AGENDADA)));

        assertThat(service.listar(new UsuarioLogado(1L, Perfil.MEDICO))).hasSize(2);
        assertThat(service.listar(new UsuarioLogado(2L, Perfil.ENFERMEIRO))).hasSize(2);
    }

    @Test
    @DisplayName("Paciente não acessa consulta de outro paciente (403), mas acessa a própria")
    void pacienteNaoAcessaConsultaDeOutro() {
        when(consultaRepository.findWithPessoasById(10L))
                .thenReturn(Optional.of(consulta(10L, ana, StatusConsulta.AGENDADA)));

        assertThat(service.buscar(10L, new UsuarioLogado(3L, Perfil.PACIENTE)).id()).isEqualTo(10L);
        assertThatThrownBy(() -> service.buscar(10L, new UsuarioLogado(4L, Perfil.PACIENTE)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Enfermeiro acessa a consulta de qualquer paciente")
    void enfermeiroAcessaQualquerConsulta() {
        when(consultaRepository.findWithPessoasById(10L))
                .thenReturn(Optional.of(consulta(10L, ana, StatusConsulta.AGENDADA)));

        assertThat(service.buscar(10L, new UsuarioLogado(2L, Perfil.ENFERMEIRO)).id()).isEqualTo(10L);
    }

    private Consulta consulta(Long id, Usuario paciente, StatusConsulta status) {
        Consulta consulta = new Consulta(paciente, medico, DATA_FUTURA, "Rotina");
        ReflectionTestUtils.setField(consulta, "id", id);
        consulta.setStatus(status);
        return consulta;
    }

    private static Usuario usuario(Long id, String nome, Perfil perfil) {
        Usuario usuario = new Usuario(nome, nome.toLowerCase().replace(' ', '.') + "@hospital.com", "hash", perfil);
        ReflectionTestUtils.setField(usuario, "id", id);
        return usuario;
    }
}

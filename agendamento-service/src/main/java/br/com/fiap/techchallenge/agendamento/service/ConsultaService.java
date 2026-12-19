package br.com.fiap.techchallenge.agendamento.service;

import br.com.fiap.techchallenge.agendamento.dto.ConsultaRequest;
import br.com.fiap.techchallenge.agendamento.dto.ConsultaResponse;
import br.com.fiap.techchallenge.agendamento.dto.ProntuarioRequest;
import br.com.fiap.techchallenge.agendamento.exception.ConflitoException;
import br.com.fiap.techchallenge.agendamento.exception.RecursoNaoEncontradoException;
import br.com.fiap.techchallenge.agendamento.exception.RegraNegocioException;
import br.com.fiap.techchallenge.agendamento.model.Consulta;
import br.com.fiap.techchallenge.agendamento.model.Perfil;
import br.com.fiap.techchallenge.agendamento.model.StatusConsulta;
import br.com.fiap.techchallenge.agendamento.model.Usuario;
import br.com.fiap.techchallenge.agendamento.repository.ConsultaRepository;
import br.com.fiap.techchallenge.agendamento.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Regras de negócio das consultas.
 *
 * <p>Aqui ficam as regras que dependem dos dados: não se edita consulta cancelada,
 * o médico não pode ter dois horários iguais etc.
 */
@Service
public class ConsultaService {

    private final ConsultaRepository consultaRepository;
    private final UsuarioRepository usuarioRepository;

    public ConsultaService(ConsultaRepository consultaRepository, UsuarioRepository usuarioRepository) {
        this.consultaRepository = consultaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional
    public ConsultaResponse criar(ConsultaRequest request) {
        Usuario paciente = buscarUsuario(request.pacienteId(), Perfil.PACIENTE, "paciente");
        Usuario medico = buscarUsuario(request.medicoId(), Perfil.MEDICO, "médico");
        validarHorarioLivre(medico.getId(), request.dataHora(), null);

        Consulta consulta = new Consulta(paciente, medico, request.dataHora(), request.motivo());
        return ConsultaResponse.de(consultaRepository.save(consulta));
    }

    @Transactional
    public ConsultaResponse atualizar(Long id, ConsultaRequest request) {
        Consulta consulta = buscarConsulta(id);
        exigirAgendada(consulta, "Somente consultas agendadas podem ser alteradas.");

        Usuario paciente = buscarUsuario(request.pacienteId(), Perfil.PACIENTE, "paciente");
        Usuario medico = buscarUsuario(request.medicoId(), Perfil.MEDICO, "médico");
        validarHorarioLivre(medico.getId(), request.dataHora(), consulta.getId());

        consulta.setPaciente(paciente);
        consulta.setMedico(medico);
        consulta.setDataHora(request.dataHora());
        consulta.setMotivo(request.motivo());
        return ConsultaResponse.de(consultaRepository.saveAndFlush(consulta));
    }

    @Transactional
    public ConsultaResponse cancelar(Long id) {
        Consulta consulta = buscarConsulta(id);
        exigirAgendada(consulta, "Somente consultas agendadas podem ser canceladas.");

        consulta.setStatus(StatusConsulta.CANCELADA);
        return ConsultaResponse.de(consultaRepository.saveAndFlush(consulta));
    }

    @Transactional
    public ConsultaResponse registrarProntuario(Long id, ProntuarioRequest request) {
        Consulta consulta = buscarConsulta(id);
        if (consulta.getStatus() == StatusConsulta.CANCELADA) {
            throw new RegraNegocioException("Não é possível registrar prontuário em consulta cancelada.");
        }

        consulta.setProntuario(request.prontuario());
        return ConsultaResponse.de(consultaRepository.saveAndFlush(consulta));
    }

    @Transactional(readOnly = true)
    public List<ConsultaResponse> listar() {
        return consultaRepository.findAllByOrderByDataHoraDesc().stream().map(ConsultaResponse::de).toList();
    }

    @Transactional(readOnly = true)
    public ConsultaResponse buscar(Long id) {
        return ConsultaResponse.de(buscarConsulta(id));
    }

    private Consulta buscarConsulta(Long id) {
        return consultaRepository.findWithPessoasById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Consulta " + id + " não encontrada."));
    }

    /** Busca o usuário e confere se ele tem o perfil esperado (ex.: o médico da consulta precisa ser MEDICO). */
    private Usuario buscarUsuario(Long id, Perfil perfilEsperado, String papel) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("O " + papel + " " + id + " não existe."));
        if (usuario.getPerfil() != perfilEsperado) {
            throw new RegraNegocioException("O usuário " + id + " não é um " + papel + ".");
        }
        return usuario;
    }

    private void validarHorarioLivre(Long medicoId, LocalDateTime dataHora, Long consultaAtualId) {
        if (consultaRepository.existeConflitoDeHorario(medicoId, dataHora, consultaAtualId)) {
            throw new ConflitoException("O médico já tem uma consulta agendada nesse horário.");
        }
    }

    private static void exigirAgendada(Consulta consulta, String mensagem) {
        if (consulta.getStatus() != StatusConsulta.AGENDADA) {
            throw new RegraNegocioException(mensagem);
        }
    }
}

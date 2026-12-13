package br.com.fiap.techchallenge.agendamento.repository;

import br.com.fiap.techchallenge.agendamento.model.Consulta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConsultaRepository extends JpaRepository<Consulta, Long> {

    /** Consultas de um paciente, das mais recentes para as mais antigas. */
    List<Consulta> findByPacienteIdOrderByDataHoraDesc(Long pacienteId);
}

package br.com.fiap.techchallenge.agendamento.repository;

import br.com.fiap.techchallenge.agendamento.model.Consulta;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ConsultaRepository extends JpaRepository<Consulta, Long> {

    /*
     * @EntityGraph carrega paciente e médico na mesma consulta SQL (JOIN),
     * evitando uma ida extra ao banco para cada consulta da lista (problema N+1).
     */

    @EntityGraph(attributePaths = {"paciente", "medico"})
    List<Consulta> findAllByOrderByDataHoraDesc();

    /** Consultas de um paciente, das mais recentes para as mais antigas. */
    @EntityGraph(attributePaths = {"paciente", "medico"})
    List<Consulta> findByPacienteIdOrderByDataHoraDesc(Long pacienteId);

    @EntityGraph(attributePaths = {"paciente", "medico"})
    Optional<Consulta> findWithPessoasById(Long id);

    /**
     * Verifica se o médico já tem outra consulta agendada no mesmo horário.
     * {@code ignorarId} é a própria consulta, na edição (na criação, passe null).
     */
    @Query("""
            select count(c) > 0 from Consulta c
            where c.medico.id = :medicoId
              and c.dataHora = :dataHora
              and c.status = br.com.fiap.techchallenge.agendamento.model.StatusConsulta.AGENDADA
              and (:ignorarId is null or c.id <> :ignorarId)
            """)
    boolean existeConflitoDeHorario(@Param("medicoId") Long medicoId,
                                    @Param("dataHora") LocalDateTime dataHora,
                                    @Param("ignorarId") Long ignorarId);
}

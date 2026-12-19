package br.com.fiap.techchallenge.agendamento.repository;

import br.com.fiap.techchallenge.agendamento.model.EventoPendente;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EventoPendenteRepository extends JpaRepository<EventoPendente, Long> {

    /** Os pendentes mais antigos primeiro, limitados ao tamanho do lote. */
    List<EventoPendente> findAllByOrderByCriadoEmAsc(Pageable lote);
}

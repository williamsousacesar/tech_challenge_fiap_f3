package br.com.fiap.techchallenge.notificacao.repository;

import br.com.fiap.techchallenge.notificacao.model.Notificacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificacaoRepository extends JpaRepository<Notificacao, Long> {

    /** Usado para saber se o evento já foi processado (mensagem repetida). */
    boolean existsByEventId(UUID eventId);

    long countByEventId(UUID eventId);

    /** Notificações de um paciente, da mais recente para a mais antiga. */
    List<Notificacao> findByPacienteIdOrderByEnviadaEmDesc(Long pacienteId);
}

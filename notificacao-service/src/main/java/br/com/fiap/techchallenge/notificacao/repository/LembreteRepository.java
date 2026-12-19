package br.com.fiap.techchallenge.notificacao.repository;

import br.com.fiap.techchallenge.notificacao.model.Lembrete;
import br.com.fiap.techchallenge.notificacao.model.StatusLembrete;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface LembreteRepository extends JpaRepository<Lembrete, Long> {

    Optional<Lembrete> findByConsultaId(Long consultaId);

    /** Ids dos lembretes com o status informado cuja consulta está no intervalo (de, ate]. */
    @Query("""
            select l.id from Lembrete l
            where l.status = :status and l.dataHoraConsulta > :de and l.dataHoraConsulta <= :ate
            order by l.dataHoraConsulta""")
    List<Long> findIdsNaJanela(@Param("status") StatusLembrete status,
                               @Param("de") LocalDateTime de,
                               @Param("ate") LocalDateTime ate);

    /**
     * Carrega o lembrete travando a linha (SELECT ... FOR UPDATE) até o fim da transação.
     * Se duas instâncias do serviço rodarem o job ao mesmo tempo, a segunda espera e já encontra o lembrete enviado.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lembrete l where l.id = :id")
    Optional<Lembrete> findParaEnvio(@Param("id") Long id);
}

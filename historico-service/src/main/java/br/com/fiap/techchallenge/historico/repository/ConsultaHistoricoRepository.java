package br.com.fiap.techchallenge.historico.repository;

import br.com.fiap.techchallenge.historico.model.ConsultaHistorico;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ConsultaHistoricoRepository extends JpaRepository<ConsultaHistorico, Long> {

    /**
     * Carrega a linha travando-a (SELECT ... FOR UPDATE) até o fim da transação: dois eventos da mesma
     * consulta processados ao mesmo tempo são aplicados um depois do outro, sem que um apague o outro.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from ConsultaHistorico h where h.consultaId = :consultaId")
    Optional<ConsultaHistorico> findParaAtualizar(@Param("consultaId") Long consultaId);
}

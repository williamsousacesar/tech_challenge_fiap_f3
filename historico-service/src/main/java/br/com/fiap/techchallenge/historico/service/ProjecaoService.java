package br.com.fiap.techchallenge.historico.service;

import br.com.fiap.techchallenge.historico.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.historico.messaging.TipoEventoConsulta;
import br.com.fiap.techchallenge.historico.model.ConsultaHistorico;
import br.com.fiap.techchallenge.historico.repository.ConsultaHistoricoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Projeta os eventos de consulta na tabela {@code consulta_historico} (upsert por consultaId).
 *
 * <p><b>Regra de ordem:</b> o agendamento incrementa a {@code versao} da consulta a cada mudança.
 * Um evento só é aplicado se a versão dele for maior que a já salva. Assim:
 * <ul>
 *   <li>um evento atrasado (versão menor) não sobrescreve um estado mais novo;</li>
 *   <li>um evento repetido (mesma versão) é ignorado: o processamento é idempotente.</li>
 * </ul>
 *
 * <p>O prontuário tem um controle próprio ({@code prontuarioVersao}), porque só chega nos eventos
 * {@code PRONTUARIO_ATUALIZADO}. Assim uma edição posterior (que não traz prontuário) não o apaga, e um
 * evento de prontuário que chegou depois de uma edição mais nova ainda registra o prontuário.
 */
@Service
public class ProjecaoService {

    private static final Logger log = LoggerFactory.getLogger(ProjecaoService.class);

    private final ConsultaHistoricoRepository repository;
    private final Clock clock;

    public ProjecaoService(ConsultaHistoricoRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** @return {@code true} se o evento mudou alguma coisa no histórico */
    @Transactional
    public boolean aplicar(ConsultaEvent evento) {
        ConsultaHistorico historico = repository.findParaAtualizar(evento.consultaId())
                .orElseGet(() -> ConsultaHistorico.nova(evento.consultaId()));
        long versao = evento.versao();
        Instant agora = clock.instant();
        boolean mudou = false;

        if (versao > historico.getVersao()) {
            historico.aplicarDados(versao, evento.pacienteId(), evento.pacienteNome(), evento.medicoId(),
                    evento.medicoNome(), evento.dataHora(), evento.status(), evento.eventId(), agora);
            mudou = true;
        }

        if (evento.tipo() == TipoEventoConsulta.PRONTUARIO_ATUALIZADO
                && (historico.getProntuarioVersao() == null || versao > historico.getProntuarioVersao())) {
            historico.aplicarProntuario(versao, evento.prontuario(), evento.eventId(), agora);
            mudou = true;
        }

        if (!mudou) {
            log.info("Evento {} (consulta {}, versão {}) é antigo ou repetido; histórico mantido na versão {}",
                    evento.eventId(), evento.consultaId(), versao, historico.getVersao());
            return false;
        }

        repository.save(historico);
        log.info("Histórico atualizado: consultaId={}, tipo={}, versao={}", evento.consultaId(), evento.tipo(), versao);
        return true;
    }
}

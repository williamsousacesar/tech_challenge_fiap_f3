package br.com.fiap.techchallenge.agendamento.service;

import br.com.fiap.techchallenge.agendamento.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.agendamento.model.EventoPendente;
import br.com.fiap.techchallenge.agendamento.repository.EventoPendenteRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Guarda e recupera os eventos que não puderam ser publicados.
 *
 * <p>O {@code guardar} usa {@link Propagation#REQUIRES_NEW}: ele é chamado depois do commit da consulta
 * (no listener AFTER_COMMIT), quando a transação original já terminou. Sem uma transação nova,
 * o INSERT não seria confirmado no banco.
 */
@Service
public class EventoPendenteService {

    private final EventoPendenteRepository repository;
    private final ObjectMapper objectMapper;

    public EventoPendenteService(EventoPendenteRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void guardar(ConsultaEvent evento, String erro) {
        repository.save(new EventoPendente(evento.eventId(), evento.tipo().name(), evento.consultaId(),
                paraJson(evento), erro));
    }

    @Transactional(readOnly = true)
    public List<EventoPendente> proximoLote(int tamanho) {
        return repository.findAllByOrderByCriadoEmAsc(PageRequest.of(0, tamanho));
    }

    @Transactional
    public void remover(Long id) {
        repository.deleteById(id);
    }

    @Transactional
    public void registrarFalha(Long id, String erro) {
        repository.findById(id).ifPresent(pendente -> pendente.registrarFalha(erro));
    }

    public ConsultaEvent paraEvento(EventoPendente pendente) {
        try {
            return objectMapper.readValue(pendente.getPayload(), ConsultaEvent.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Payload inválido no evento pendente " + pendente.getId(), e);
        }
    }

    private String paraJson(ConsultaEvent evento) {
        try {
            return objectMapper.writeValueAsString(evento);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Não foi possível serializar o evento " + evento.eventId(), e);
        }
    }
}

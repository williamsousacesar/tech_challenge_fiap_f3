package br.com.fiap.techchallenge.agendamento.service;

import br.com.fiap.techchallenge.agendamento.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.agendamento.messaging.ConsultaEventPublisher;
import br.com.fiap.techchallenge.agendamento.messaging.PublicacaoEventoException;
import br.com.fiap.techchallenge.agendamento.messaging.TipoEventoConsulta;
import br.com.fiap.techchallenge.agendamento.model.EventoPendente;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReenvioEventosJobTest {

    @Mock
    private EventoPendenteService pendentes;

    @Mock
    private ConsultaEventPublisher publisher;

    private ReenvioEventosJob job;

    private EventoPendente primeiro;
    private EventoPendente segundo;

    @BeforeEach
    void preparar() {
        job = new ReenvioEventosJob(pendentes, publisher, 50);
        primeiro = pendente(1L);
        segundo = pendente(2L);
        when(pendentes.proximoLote(50)).thenReturn(List.of(primeiro, segundo));
        when(pendentes.paraEvento(any())).thenAnswer(inv -> evento());
    }

    @Test
    @DisplayName("Reenvia todos e apaga cada pendente confirmado")
    void reenviaEApaga() {
        job.reenviarPendentes();

        verify(publisher, times(2)).reenviar(any());
        verify(pendentes).remover(1L);
        verify(pendentes).remover(2L);
    }

    @Test
    @DisplayName("Na primeira falha, registra a tentativa e para (o resto fica para a próxima execução)")
    void paraNaPrimeiraFalha() {
        doThrow(new PublicacaoEventoException("broker fora")).when(publisher).reenviar(any());

        job.reenviarPendentes();

        verify(publisher, times(1)).reenviar(any());
        verify(pendentes).registrarFalha(eq(1L), anyString());
        verify(pendentes, never()).remover(anyLong());
    }

    @Test
    @DisplayName("Com o circuito aberto, não tenta e não conta como falha do evento")
    void circuitoAbertoNaoContaFalha() {
        doThrow(CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("rabbitmq")))
                .when(publisher).reenviar(any());

        job.reenviarPendentes();

        verify(pendentes, never()).registrarFalha(anyLong(), anyString());
        verify(pendentes, never()).remover(anyLong());
    }

    private static EventoPendente pendente(Long id) {
        EventoPendente pendente = new EventoPendente(UUID.randomUUID(), "CRIADA", 10L, "{}", "erro");
        ReflectionTestUtils.setField(pendente, "id", id);
        return pendente;
    }

    private static ConsultaEvent evento() {
        return new ConsultaEvent(UUID.randomUUID(), TipoEventoConsulta.CRIADA, 10L, 0L, 3L, "Ana", "ana@x.com",
                1L, "Dra. Carla", null, null, null, Instant.now());
    }
}

package br.com.fiap.techchallenge.agendamento.messaging;

import br.com.fiap.techchallenge.agendamento.dto.ConsultaRequest;
import br.com.fiap.techchallenge.agendamento.dto.ConsultaResponse;
import br.com.fiap.techchallenge.agendamento.model.EventoPendente;
import br.com.fiap.techchallenge.agendamento.repository.EventoPendenteRepository;
import br.com.fiap.techchallenge.agendamento.service.ConsultaService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Resiliência com o RabbitMQ fora do ar: a porta 1 não tem nenhum broker, então toda publicação falha.
 * O banco é um PostgreSQL real (Testcontainers). O job de reenvio fica desligado para o teste controlar o estado.
 */
@SpringBootTest(properties = {
        "spring.rabbitmq.host=localhost",
        "spring.rabbitmq.port=1",
        "agendamento.jobs.enabled=false"
})
@Testcontainers
class PublicacaoResilienteIntegrationTest {

    private static final AtomicInteger HORARIOS = new AtomicInteger();

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private ConsultaService consultaService;

    @Autowired
    private EventoPendenteRepository pendentes;

    @Autowired
    private CircuitBreakerRegistry circuitBreakers;

    private CircuitBreaker circuito;

    @BeforeEach
    void limpar() {
        pendentes.deleteAll();
        circuito = circuitBreakers.circuitBreaker(ConsultaEventPublisher.RABBITMQ);
        circuito.reset();
    }

    @Test
    @DisplayName("Broker fora: a consulta é criada, o evento vira pendente e o circuito abre")
    void brokerForaGuardaPendente() {
        ConsultaResponse consulta = consultaService.criar(novaConsulta());

        List<EventoPendente> guardados = pendentes.findAll();
        assertThat(guardados).hasSize(1);
        EventoPendente pendente = guardados.getFirst();
        assertThat(pendente.getConsultaId()).isEqualTo(consulta.id());
        assertThat(pendente.getTipo()).isEqualTo("CRIADA");
        assertThat(pendente.getPayload()).contains(pendente.getEventId().toString());
        assertThat(pendente.getUltimoErro()).isNotBlank();

        // 3 tentativas (retry) falharam: a taxa de falha passou de 50% e o circuito abriu.
        assertThat(circuito.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    @DisplayName("Com o circuito aberto, o evento vai direto para pendente, sem tentar o broker")
    void circuitoAbertoVaiDiretoParaPendente() {
        circuito.transitionToOpenState();
        long chamadasAntes = circuito.getMetrics().getNumberOfNotPermittedCalls();

        consultaService.criar(novaConsulta());

        assertThat(pendentes.count()).isEqualTo(1);
        assertThat(circuito.getMetrics().getNumberOfNotPermittedCalls()).isEqualTo(chamadasAntes + 1);
    }

    private static ConsultaRequest novaConsulta() {
        LocalDateTime horario = LocalDateTime.now().plusDays(20 + HORARIOS.incrementAndGet())
                .truncatedTo(ChronoUnit.HOURS);
        return new ConsultaRequest(3L, 1L, horario, "Rotina");
    }
}

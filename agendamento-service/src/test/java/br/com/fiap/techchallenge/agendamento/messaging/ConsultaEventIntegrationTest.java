package br.com.fiap.techchallenge.agendamento.messaging;

import br.com.fiap.techchallenge.agendamento.dto.ConsultaRequest;
import br.com.fiap.techchallenge.agendamento.dto.ConsultaResponse;
import br.com.fiap.techchallenge.agendamento.dto.ProntuarioRequest;
import br.com.fiap.techchallenge.agendamento.model.StatusConsulta;
import br.com.fiap.techchallenge.agendamento.repository.ConsultaRepository;
import br.com.fiap.techchallenge.agendamento.repository.EventoPendenteRepository;
import br.com.fiap.techchallenge.agendamento.service.ConsultaService;
import br.com.fiap.techchallenge.agendamento.service.EventoPendenteService;
import br.com.fiap.techchallenge.agendamento.service.ReenvioEventosJob;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Teste de integração da publicação de eventos, com PostgreSQL e RabbitMQ reais (Testcontainers).
 *
 * <p>Uma fila de teste é ligada à exchange com o padrão {@code consulta.#} (recebe todos os eventos),
 * como faríamos pelo painel do RabbitMQ.
 */
@SpringBootTest(properties = "agendamento.jobs.enabled=false") // o teste chama o job de reenvio quando quer
@Testcontainers
class ConsultaEventIntegrationTest {

    private static final String FILA_TESTE = "teste.consultas";
    private static final long ESPERA_MS = 5_000;
    private static final AtomicInteger HORARIOS = new AtomicInteger();

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:4.1-management-alpine");

    @Autowired
    private ConsultaService consultaService;

    @Autowired
    private ConsultaRepository consultaRepository;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private TopicExchange consultasExchange;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EventoPendenteService eventoPendenteService;

    @Autowired
    private EventoPendenteRepository eventoPendenteRepository;

    @Autowired
    private ReenvioEventosJob reenvioEventosJob;

    @BeforeEach
    void criarFilaDeTeste() {
        Queue fila = new Queue(FILA_TESTE, false);
        amqpAdmin.declareQueue(fila);
        amqpAdmin.declareBinding(BindingBuilder.bind(fila).to(consultasExchange).with("consulta.#"));
        amqpAdmin.purgeQueue(FILA_TESTE, false);
    }

    @Test
    @DisplayName("Criar consulta publica consulta.criada em JSON com eventId e dados da consulta")
    void criarPublicaEvento() {
        ConsultaResponse consulta = consultaService.criar(novaConsulta());

        Message mensagem = rabbitTemplate.receive(FILA_TESTE, ESPERA_MS);
        assertThat(mensagem).as("mensagem publicada").isNotNull();
        assertThat(mensagem.getMessageProperties().getReceivedRoutingKey()).isEqualTo("consulta.criada");
        assertThat(mensagem.getMessageProperties().getContentType()).isEqualTo("application/json");

        ConsultaEvent evento = lerEvento(mensagem);
        assertThat(evento.eventId()).isNotNull();
        assertThat(mensagem.getMessageProperties().getMessageId()).isEqualTo(evento.eventId().toString());
        assertThat(evento.tipo()).isEqualTo(TipoEventoConsulta.CRIADA);
        assertThat(evento.consultaId()).isEqualTo(consulta.id());
        assertThat(evento.pacienteEmail()).isEqualTo("ana.paciente@hospital.com");
        assertThat(evento.medicoNome()).isEqualTo("Dra. Carla Mendes");
        assertThat(evento.status()).isEqualTo(StatusConsulta.AGENDADA);
        assertThat(evento.prontuario()).isNull();
    }

    @Test
    @DisplayName("Ciclo completo: cada mudança sai com a routing key certa e a versão crescente")
    void cicloCompletoComRoutingKeys() {
        ConsultaResponse consulta = consultaService.criar(novaConsulta());
        ConsultaRequest alteracao = new ConsultaRequest(3L, 1L, proximoHorario(), "Retorno");
        consultaService.atualizar(consulta.id(), alteracao);
        consultaService.registrarProntuario(consulta.id(), new ProntuarioRequest("Pressão normal."));
        consultaService.cancelar(consulta.id());

        ConsultaEvent criada = receber("consulta.criada");
        ConsultaEvent atualizada = receber("consulta.atualizada");
        ConsultaEvent prontuario = receber("consulta.prontuario.atualizado");
        ConsultaEvent cancelada = receber("consulta.cancelada");

        assertThat(prontuario.prontuario()).isEqualTo("Pressão normal.");
        assertThat(cancelada.prontuario()).as("evento comum sem dado clínico").isNull();
        assertThat(cancelada.status()).isEqualTo(StatusConsulta.CANCELADA);
        assertThat(atualizada.versao()).isGreaterThan(criada.versao());
        assertThat(prontuario.versao()).isGreaterThan(atualizada.versao());
        assertThat(cancelada.versao()).isGreaterThan(prontuario.versao());
    }

    @Test
    @DisplayName("Transação com rollback não grava a consulta nem publica evento")
    void rollbackNaoPublica() {
        long antes = consultaRepository.count();

        transactionTemplate.executeWithoutResult(status -> {
            consultaService.criar(novaConsulta());
            status.setRollbackOnly();
        });

        assertThat(consultaRepository.count()).isEqualTo(antes);
        assertThat(rabbitTemplate.receive(FILA_TESTE, 2_000)).as("nenhuma mensagem").isNull();
    }

    @Test
    @DisplayName("O job reenvia o evento pendente quando o broker está no ar e apaga o pendente")
    void jobReenviaPendente() {
        ConsultaResponse consulta = consultaService.criar(novaConsulta());
        receber("consulta.criada"); // descarta o evento da criação

        // Simula um evento que ficou guardado enquanto o broker estava fora.
        ConsultaEvent guardado = new ConsultaEvent(UUID.randomUUID(), TipoEventoConsulta.CANCELADA,
                consulta.id(), 1L, 3L, "Ana Souza", "ana.paciente@hospital.com", 1L, "Dra. Carla Mendes",
                consulta.dataHora(), StatusConsulta.CANCELADA, null, Instant.now());
        eventoPendenteService.guardar(guardado, "broker fora");
        assertThat(eventoPendenteRepository.count()).isEqualTo(1);

        reenvioEventosJob.reenviarPendentes();

        ConsultaEvent reenviado = receber("consulta.cancelada");
        assertThat(reenviado.eventId()).as("mesmo eventId do evento original").isEqualTo(guardado.eventId());
        assertThat(eventoPendenteRepository.count()).isZero();
    }

    private ConsultaEvent receber(String routingKeyEsperada) {
        Message mensagem = rabbitTemplate.receive(FILA_TESTE, ESPERA_MS);
        assertThat(mensagem).as("mensagem " + routingKeyEsperada).isNotNull();
        assertThat(mensagem.getMessageProperties().getReceivedRoutingKey()).isEqualTo(routingKeyEsperada);
        return lerEvento(mensagem);
    }

    /** Lê o JSON do corpo da mensagem, como faria um consumidor de outro serviço. */
    private ConsultaEvent lerEvento(Message mensagem) {
        try {
            return objectMapper.readValue(mensagem.getBody(), ConsultaEvent.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Consulta da paciente Ana (id 3) com a médica do seed (id 1), sempre em horário inédito. */
    private static ConsultaRequest novaConsulta() {
        return new ConsultaRequest(3L, 1L, proximoHorario(), "Rotina");
    }

    private static LocalDateTime proximoHorario() {
        return LocalDateTime.now().plusDays(10 + HORARIOS.incrementAndGet()).truncatedTo(ChronoUnit.HOURS);
    }
}

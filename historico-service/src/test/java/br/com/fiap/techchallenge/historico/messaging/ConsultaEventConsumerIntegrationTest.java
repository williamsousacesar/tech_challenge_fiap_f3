package br.com.fiap.techchallenge.historico.messaging;

import br.com.fiap.techchallenge.historico.model.ConsultaHistorico;
import br.com.fiap.techchallenge.historico.model.StatusConsulta;
import br.com.fiap.techchallenge.historico.repository.ConsultaHistoricoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Projeção de ponta a ponta com PostgreSQL e RabbitMQ reais (Testcontainers). As mensagens são
 * publicadas como o agendamento publica: JSON com o cabeçalho {@code __TypeId__} da classe dele.
 */
@SpringBootTest
@Testcontainers
class ConsultaEventConsumerIntegrationTest {

    private static final String TYPE_ID_AGENDAMENTO = "br.com.fiap.techchallenge.agendamento.messaging.ConsultaEvent";
    private static final Duration ESPERA = Duration.ofSeconds(15);
    private static final AtomicLong CONSULTAS = new AtomicLong(100);
    private static final LocalDateTime HORARIO = LocalDateTime.of(2027, 3, 10, 14, 30);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:4.1-management-alpine");

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private ConsultaHistoricoRepository repository;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${eventos.exchange}")
    private String exchange;

    @Value("${eventos.dlq}")
    private String dlq;

    @BeforeEach
    void limparDlq() {
        amqpAdmin.purgeQueue(dlq, false);
    }

    @Test
    @DisplayName("criação e edição se refletem na tabela consulta_historico")
    void criacaoEEdicao() {
        long id = CONSULTAS.incrementAndGet();

        publicar(evento(id, TipoEventoConsulta.CRIADA, 0, HORARIO, StatusConsulta.AGENDADA, null));
        aguardarVersao(id, 0);
        publicar(evento(id, TipoEventoConsulta.ATUALIZADA, 1, HORARIO.plusDays(1), StatusConsulta.AGENDADA, null));
        aguardarVersao(id, 1);

        ConsultaHistorico historico = repository.findById(id).orElseThrow();
        assertThat(historico.getDataHora()).isEqualTo(HORARIO.plusDays(1));
        assertThat(historico.getPacienteNome()).isEqualTo("Ana Souza");
        assertThat(historico.getMedicoNome()).isEqualTo("Dra. Carla Mendes");
    }

    @Test
    @DisplayName("evento antigo chegando atrasado não sobrescreve o estado atual")
    void eventoAtrasado() {
        long id = CONSULTAS.incrementAndGet();

        // A edição (versão 1) chega antes da criação (versão 0).
        publicar(evento(id, TipoEventoConsulta.ATUALIZADA, 1, HORARIO.plusDays(1), StatusConsulta.AGENDADA, null));
        aguardarVersao(id, 1);
        publicar(evento(id, TipoEventoConsulta.CRIADA, 0, HORARIO, StatusConsulta.AGENDADA, null));
        // Um evento posterior na mesma fila: quando ele for aplicado, a criação atrasada já foi processada.
        publicar(evento(id, TipoEventoConsulta.CANCELADA, 2, HORARIO.plusDays(1), StatusConsulta.CANCELADA, null));
        aguardarVersao(id, 2);

        ConsultaHistorico historico = repository.findById(id).orElseThrow();
        assertThat(historico.getDataHora()).isEqualTo(HORARIO.plusDays(1)); // não voltou ao horário da criação
        assertThat(historico.getStatus()).isEqualTo(StatusConsulta.CANCELADA);
    }

    @Test
    @DisplayName("a mesma mensagem recebida duas vezes não altera nada na segunda")
    void idempotencia() {
        long id = CONSULTAS.incrementAndGet();
        ConsultaEvent criada = evento(id, TipoEventoConsulta.CRIADA, 0, HORARIO, StatusConsulta.AGENDADA, null);

        publicar(criada);
        aguardarVersao(id, 0);
        Instant primeiraAtualizacao = repository.findById(id).orElseThrow().getAtualizadoEm();
        publicar(criada);
        publicar(evento(CONSULTAS.incrementAndGet(), TipoEventoConsulta.CRIADA, 0, HORARIO,
                StatusConsulta.AGENDADA, null)); // marcador: processado depois da cópia
        await().atMost(ESPERA).until(() -> repository.existsById(CONSULTAS.get()));

        assertThat(repository.findById(id).orElseThrow().getAtualizadoEm()).isEqualTo(primeiraAtualizacao);
    }

    @Test
    @DisplayName("o evento de prontuário chega ao histórico (routing key consulta.prontuario.atualizado)")
    void prontuario() {
        long id = CONSULTAS.incrementAndGet();

        publicar(evento(id, TipoEventoConsulta.CRIADA, 0, HORARIO, StatusConsulta.AGENDADA, null));
        publicar(evento(id, TipoEventoConsulta.PRONTUARIO_ATUALIZADO, 1, HORARIO, StatusConsulta.AGENDADA,
                "Paciente estável. Retorno em 30 dias."));
        aguardarVersao(id, 1);

        assertThat(repository.findById(id).orElseThrow().getProntuario())
                .isEqualTo("Paciente estável. Retorno em 30 dias.");
    }

    @Test
    @DisplayName("JSON malformado vai para a DLQ")
    void jsonMalformado() {
        MessageProperties propriedades = new MessageProperties();
        propriedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbitTemplate.send(exchange, "consulta.criada",
                MessageBuilder.withBody("{quebrado".getBytes(StandardCharsets.UTF_8)).andProperties(propriedades).build());

        Message naDlq = rabbitTemplate.receive(dlq, ESPERA.toMillis());

        assertThat(naDlq).isNotNull();
        assertThat(new String(naDlq.getBody(), StandardCharsets.UTF_8)).isEqualTo("{quebrado");
    }

    @Test
    @DisplayName("evento sem versão é inválido e vai para a DLQ")
    void eventoSemVersao() {
        long id = CONSULTAS.incrementAndGet();
        ConsultaEvent semVersao = new ConsultaEvent(UUID.randomUUID(), TipoEventoConsulta.CRIADA, id, null, 3L,
                "Ana Souza", 1L, "Dra. Carla Mendes", HORARIO, StatusConsulta.AGENDADA, null, Instant.now());

        publicar(semVersao);

        assertThat(rabbitTemplate.receive(dlq, ESPERA.toMillis())).isNotNull();
        assertThat(repository.existsById(id)).isFalse();
    }

    // ---------------------------------------------------------------------------------------------

    private void aguardarVersao(long consultaId, long versao) {
        await().atMost(ESPERA).until(() -> repository.findById(consultaId)
                .map(h -> h.getVersao() == versao || (h.getProntuarioVersao() != null && h.getProntuarioVersao() == versao))
                .orElse(false));
    }

    private void publicar(ConsultaEvent evento) {
        try {
            MessageProperties propriedades = new MessageProperties();
            propriedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            propriedades.setHeader("__TypeId__", TYPE_ID_AGENDAMENTO);
            String routingKey = switch (evento.tipo()) {
                case CRIADA -> "consulta.criada";
                case ATUALIZADA -> "consulta.atualizada";
                case CANCELADA -> "consulta.cancelada";
                case PRONTUARIO_ATUALIZADO -> "consulta.prontuario.atualizado";
            };
            rabbitTemplate.send(exchange, routingKey,
                    MessageBuilder.withBody(objectMapper.writeValueAsBytes(evento)).andProperties(propriedades).build());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static ConsultaEvent evento(long consultaId, TipoEventoConsulta tipo, long versao, LocalDateTime dataHora,
                                        StatusConsulta status, String prontuario) {
        return new ConsultaEvent(UUID.randomUUID(), tipo, consultaId, versao, 3L, "Ana Souza", 1L,
                "Dra. Carla Mendes", dataHora, status, prontuario, Instant.now());
    }
}

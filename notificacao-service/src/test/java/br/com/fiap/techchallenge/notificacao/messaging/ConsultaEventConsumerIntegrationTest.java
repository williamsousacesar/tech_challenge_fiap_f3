package br.com.fiap.techchallenge.notificacao.messaging;

import br.com.fiap.techchallenge.notificacao.repository.NotificacaoRepository;
import br.com.fiap.techchallenge.notificacao.service.EmailSender;
import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.mail.MailSendException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Teste de integração do consumer com PostgreSQL, RabbitMQ e MailHog reais (Testcontainers).
 *
 * <p>As mensagens são publicadas como o agendamento-service publica: JSON com o cabeçalho
 * {@code __TypeId__} apontando para a classe do agendamento.
 */
@SpringBootTest(properties = "notificacao.jobs.enabled=false") // o job de lembretes não interfere nos e-mails contados
@Testcontainers
class ConsultaEventConsumerIntegrationTest {

    private static final String TYPE_ID_AGENDAMENTO = "br.com.fiap.techchallenge.agendamento.messaging.ConsultaEvent";
    private static final Duration ESPERA = Duration.ofSeconds(15);

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:4.1-management-alpine");

    @Container
    static GenericContainer<?> mailhog = new GenericContainer<>("mailhog/mailhog:v1.0.1")
            .withExposedPorts(1025, 8025)
            .waitingFor(Wait.forHttp("/api/v2/messages").forPort(8025));

    @DynamicPropertySource
    static void smtp(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", mailhog::getHost);
        registry.add("spring.mail.port", () -> mailhog.getMappedPort(1025));
    }

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private NotificacaoRepository repository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private EmailSender emailSender;

    @Value("${eventos.exchange}")
    private String exchange;

    @Value("${eventos.dlq}")
    private String dlq;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void limparDlq() {
        amqpAdmin.purgeQueue(dlq, false);
    }

    @Test
    @DisplayName("consulta criada: grava a notificação e o e-mail chega ao MailHog")
    void consultaCriadaEnviaEmail() throws Exception {
        ConsultaEvent evento = evento(TipoEventoConsulta.CRIADA);

        publicar("consulta.criada", evento);

        await().atMost(ESPERA).until(() -> repository.existsByEventId(evento.eventId()));
        await().atMost(ESPERA).until(() -> emailsPara(evento.pacienteEmail()) == 1);
        JsonNode email = buscarEmails(evento.pacienteEmail()).get("items").get(0);
        assertThat(email.at("/Content/Headers/Subject/0").asText()).isEqualTo("Consulta agendada");
    }

    @Test
    @DisplayName("a mesma mensagem recebida duas vezes gera uma única notificação e um único e-mail")
    void idempotencia() throws Exception {
        ConsultaEvent evento = evento(TipoEventoConsulta.CANCELADA);

        publicar("consulta.cancelada", evento);
        publicar("consulta.cancelada", evento);
        // Um evento posterior na mesma fila: quando ele for processado, os dois anteriores já foram.
        ConsultaEvent marcador = evento(TipoEventoConsulta.CRIADA);
        publicar("consulta.criada", marcador);

        await().atMost(ESPERA).until(() -> repository.existsByEventId(marcador.eventId()));
        assertThat(repository.countByEventId(evento.eventId())).isEqualTo(1);
        assertThat(emailsPara(evento.pacienteEmail())).isEqualTo(1);
    }

    @Test
    @DisplayName("evento de prontuário não chega à fila de notificações (LGPD)")
    void prontuarioNaoChega() {
        ConsultaEvent prontuario = evento(TipoEventoConsulta.PRONTUARIO_ATUALIZADO);
        publicar("consulta.prontuario.atualizado", prontuario);
        ConsultaEvent marcador = evento(TipoEventoConsulta.CRIADA);
        publicar("consulta.criada", marcador);

        await().atMost(ESPERA).until(() -> repository.existsByEventId(marcador.eventId()));
        assertThat(repository.existsByEventId(prontuario.eventId())).isFalse();
    }

    @Test
    @DisplayName("JSON malformado vai direto para a DLQ, sem novas tentativas")
    void jsonMalformadoVaiParaDlq() {
        MessageProperties propriedades = new MessageProperties();
        propriedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbitTemplate.send(exchange, "consulta.criada",
                MessageBuilder.withBody("{isto não é json".getBytes(StandardCharsets.UTF_8))
                        .andProperties(propriedades).build());

        Message naDlq = rabbitTemplate.receive(dlq, ESPERA.toMillis());

        assertThat(naDlq).isNotNull();
        assertThat(new String(naDlq.getBody(), StandardCharsets.UTF_8)).isEqualTo("{isto não é json");
        verify(emailSender, never()).enviar(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("evento sem e-mail do paciente é inválido e vai para a DLQ")
    void eventoSemEmailVaiParaDlq() {
        ConsultaEvent semEmail = new ConsultaEvent(UUID.randomUUID(), TipoEventoConsulta.CRIADA, 1L, 0L, 3L,
                "Paciente", null, 1L, "Médico", LocalDateTime.now().plusDays(1), "AGENDADA", Instant.now());

        publicar("consulta.criada", semEmail);

        assertThat(rabbitTemplate.receive(dlq, ESPERA.toMillis())).isNotNull();
        assertThat(repository.existsByEventId(semEmail.eventId())).isFalse();
    }

    @Test
    @DisplayName("SMTP falha duas vezes e volta: o retry com backoff entrega na terceira tentativa")
    void retryRecuperaFalhaPassageira() throws Exception {
        doThrow(new MailSendException("SMTP fora"))
                .doThrow(new MailSendException("SMTP fora"))
                .doCallRealMethod()
                .when(emailSender).enviar(anyString(), anyString(), anyString());
        ConsultaEvent evento = evento(TipoEventoConsulta.ATUALIZADA);

        publicar("consulta.atualizada", evento);

        await().atMost(ESPERA).until(() -> repository.existsByEventId(evento.eventId()));
        verify(emailSender, times(3)).enviar(anyString(), anyString(), anyString());
        assertThat(emailsPara(evento.pacienteEmail())).isEqualTo(1);
        assertThat(rabbitTemplate.receive(dlq, 500)).isNull();
    }

    @Test
    @DisplayName("SMTP fora em todas as tentativas: a mensagem vai para a DLQ e nada fica gravado")
    void retryEsgotadoVaiParaDlq() {
        doThrow(new MailSendException("SMTP fora")).when(emailSender).enviar(anyString(), anyString(), anyString());
        ConsultaEvent evento = evento(TipoEventoConsulta.CRIADA);

        publicar("consulta.criada", evento);

        Message naDlq = rabbitTemplate.receive(dlq, ESPERA.toMillis());
        assertThat(naDlq).isNotNull();
        verify(emailSender, times(3)).enviar(anyString(), anyString(), anyString());
        assertThat(repository.existsByEventId(evento.eventId())).isFalse(); // transação desfeita
    }

    // ---------------------------------------------------------------------------------------------

    /** Publica o evento do mesmo jeito que o agendamento-service. */
    private void publicar(String routingKey, ConsultaEvent evento) {
        try {
            MessageProperties propriedades = new MessageProperties();
            propriedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            propriedades.setHeader("__TypeId__", TYPE_ID_AGENDAMENTO);
            propriedades.setMessageId(String.valueOf(evento.eventId()));
            rabbitTemplate.send(exchange, routingKey,
                    MessageBuilder.withBody(objectMapper.writeValueAsBytes(evento)).andProperties(propriedades).build());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ConsultaEvent evento(TipoEventoConsulta tipo) {
        String email = "paciente-" + UUID.randomUUID() + "@teste.com";
        return new ConsultaEvent(UUID.randomUUID(), tipo, 10L, 0L, 3L, "Ana Paciente", email,
                1L, "Dr. Carlos Médico", LocalDateTime.now().plusDays(2).truncatedTo(ChronoUnit.MINUTES),
                "AGENDADA", Instant.now());
    }

    private int emailsPara(String destinatario) throws IOException, InterruptedException {
        return buscarEmails(destinatario).get("total").asInt();
    }

    /** Consulta a API do MailHog pelos e-mails enviados a um destinatário. */
    private JsonNode buscarEmails(String destinatario) throws IOException, InterruptedException {
        URI uri = URI.create("http://%s:%d/api/v2/search?kind=to&query=%s".formatted(
                mailhog.getHost(), mailhog.getMappedPort(8025), URLEncoder.encode(destinatario, StandardCharsets.UTF_8)));
        HttpResponse<String> resposta = http.send(HttpRequest.newBuilder(uri).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        return objectMapper.readTree(resposta.body());
    }
}

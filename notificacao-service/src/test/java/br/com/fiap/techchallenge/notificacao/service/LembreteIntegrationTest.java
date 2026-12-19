package br.com.fiap.techchallenge.notificacao.service;

import br.com.fiap.techchallenge.notificacao.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.notificacao.messaging.TipoEventoConsulta;
import br.com.fiap.techchallenge.notificacao.model.StatusLembrete;
import br.com.fiap.techchallenge.notificacao.repository.LembreteRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Lembretes de ponta a ponta: o evento chega pela fila, o lembrete é programado e o job
 * (chamado direto pelo teste, sem esperar o cron) envia o e-mail para o MailHog.
 */
@SpringBootTest(properties = "notificacao.jobs.enabled=false")
@Testcontainers
class LembreteIntegrationTest {

    private static final Duration ESPERA = Duration.ofSeconds(15);
    private static final AtomicLong CONSULTAS = new AtomicLong(1_000);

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
    private LembreteScheduler scheduler;

    @Autowired
    private LembreteRepository lembretes;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Clock clock;

    @Value("${eventos.exchange}")
    private String exchange;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    @DisplayName("consulta daqui a 2 h: o lembrete chega ao MailHog e não se repete na execução seguinte")
    void lembreteEnviadoUmaVez() throws Exception {
        long consultaId = CONSULTAS.incrementAndGet();
        String email = emailNovo();
        publicar(evento(TipoEventoConsulta.CRIADA, consultaId, 0, email, agora().plusHours(2)));
        aguardarLembrete(consultaId, StatusLembrete.PENDENTE);

        scheduler.enviarLembretes();
        scheduler.enviarLembretes();

        assertThat(lembretes.findByConsultaId(consultaId).orElseThrow().getStatus()).isEqualTo(StatusLembrete.ENVIADO);
        assertThat(emails(email, "Lembrete de consulta")).isEqualTo(1);
    }

    @Test
    @DisplayName("consulta daqui a 3 dias ainda está fora da janela de 24 h")
    void foraDaJanela() throws Exception {
        long consultaId = CONSULTAS.incrementAndGet();
        String email = emailNovo();
        publicar(evento(TipoEventoConsulta.CRIADA, consultaId, 0, email, agora().plusDays(3)));
        aguardarLembrete(consultaId, StatusLembrete.PENDENTE);

        scheduler.enviarLembretes();

        assertThat(emails(email, "Lembrete de consulta")).isZero();
    }

    @Test
    @DisplayName("consulta cancelada: o lembrete é invalidado e não sai")
    void canceladaNaoRecebeLembrete() throws Exception {
        long consultaId = CONSULTAS.incrementAndGet();
        String email = emailNovo();
        LocalDateTime dataHora = agora().plusHours(2);
        publicar(evento(TipoEventoConsulta.CRIADA, consultaId, 0, email, dataHora));
        publicar(evento(TipoEventoConsulta.CANCELADA, consultaId, 1, email, dataHora));
        aguardarLembrete(consultaId, StatusLembrete.CANCELADO);

        scheduler.enviarLembretes();

        assertThat(emails(email, "Lembrete de consulta")).isZero();
    }

    @Test
    @DisplayName("consulta remarcada para dentro da janela: o lembrete é reprogramado e sai no novo horário")
    void remarcadaReprograma() throws Exception {
        long consultaId = CONSULTAS.incrementAndGet();
        String email = emailNovo();
        publicar(evento(TipoEventoConsulta.CRIADA, consultaId, 0, email, agora().plusDays(3)));
        aguardarLembrete(consultaId, StatusLembrete.PENDENTE);
        scheduler.enviarLembretes();
        assertThat(emails(email, "Lembrete de consulta")).isZero();

        LocalDateTime novoHorario = agora().plusHours(3);
        publicar(evento(TipoEventoConsulta.ATUALIZADA, consultaId, 1, email, novoHorario));
        await().atMost(ESPERA).until(() ->
                novoHorario.equals(lembretes.findByConsultaId(consultaId).orElseThrow().getDataHoraConsulta()));

        scheduler.enviarLembretes();

        assertThat(emails(email, "Lembrete de consulta")).isEqualTo(1);
    }

    // ---------------------------------------------------------------------------------------------

    private LocalDateTime agora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
    }

    private void aguardarLembrete(long consultaId, StatusLembrete status) {
        await().atMost(ESPERA).until(() -> lembretes.findByConsultaId(consultaId)
                .map(l -> l.getStatus() == status).orElse(false));
    }

    private void publicar(ConsultaEvent evento) throws IOException {
        MessageProperties propriedades = new MessageProperties();
        propriedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        String routingKey = "consulta." + evento.tipo().name().toLowerCase();
        rabbitTemplate.send(exchange, routingKey,
                MessageBuilder.withBody(objectMapper.writeValueAsBytes(evento)).andProperties(propriedades).build());
    }

    private static ConsultaEvent evento(TipoEventoConsulta tipo, long consultaId, long versao, String email,
                                        LocalDateTime dataHora) {
        return new ConsultaEvent(UUID.randomUUID(), tipo, consultaId, versao, 3L, "Ana Paciente", email,
                1L, "Dr. Carlos Médico", dataHora, "AGENDADA", Instant.now());
    }

    private static String emailNovo() {
        return "paciente-" + UUID.randomUUID() + "@teste.com";
    }

    /** Quantos e-mails com o assunto informado o MailHog recebeu para o destinatário. */
    private int emails(String destinatario, String assunto) throws IOException, InterruptedException {
        URI uri = URI.create("http://%s:%d/api/v2/search?kind=to&query=%s".formatted(
                mailhog.getHost(), mailhog.getMappedPort(8025), URLEncoder.encode(destinatario, StandardCharsets.UTF_8)));
        String corpo = http.send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString()).body();
        int total = 0;
        for (var item : objectMapper.readTree(corpo).get("items")) {
            if (assunto.equals(item.at("/Content/Headers/Subject/0").asText())) {
                total++;
            }
        }
        return total;
    }
}

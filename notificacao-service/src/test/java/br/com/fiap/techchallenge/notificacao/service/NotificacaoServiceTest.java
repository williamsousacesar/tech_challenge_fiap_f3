package br.com.fiap.techchallenge.notificacao.service;

import br.com.fiap.techchallenge.notificacao.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.notificacao.messaging.TipoEventoConsulta;
import br.com.fiap.techchallenge.notificacao.model.Notificacao;
import br.com.fiap.techchallenge.notificacao.repository.NotificacaoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificacaoServiceTest {

    @Mock
    private NotificacaoRepository repository;

    @Mock
    private EmailSender emailSender;

    @Mock
    private LembreteService lembreteService;

    private static final Instant AGORA = Instant.parse("2027-03-01T12:00:00Z");

    private NotificacaoService service;

    @BeforeEach
    void criarServico() {
        service = new NotificacaoService(repository, emailSender, lembreteService, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @ParameterizedTest(name = "{0} -> \"{1}\"")
    @CsvSource({
            "CRIADA, Consulta agendada, foi agendada para 10/03/2027 às 14:30",
            "ATUALIZADA, Consulta alterada, Novo horário: 10/03/2027 às 14:30",
            "CANCELADA, Consulta cancelada, marcada para 10/03/2027 às 14:30 foi cancelada"
    })
    @DisplayName("grava a notificação e envia o e-mail com o texto de cada tipo de evento")
    void enviaNotificacao(TipoEventoConsulta tipo, String assunto, String trecho) {
        ConsultaEvent evento = evento(tipo);
        when(repository.existsByEventId(evento.eventId())).thenReturn(false);

        assertThat(service.processar(evento)).isTrue();

        ArgumentCaptor<Notificacao> gravada = ArgumentCaptor.forClass(Notificacao.class);
        verify(repository).saveAndFlush(gravada.capture());
        assertThat(gravada.getValue().getEventId()).isEqualTo(evento.eventId());
        assertThat(gravada.getValue().getTipo().name()).isEqualTo(tipo.name());
        assertThat(gravada.getValue().getEnviadaEm()).isEqualTo(AGORA);
        assertThat(gravada.getValue().getAssunto()).isEqualTo(assunto);
        assertThat(gravada.getValue().getMensagem())
                .startsWith("Olá, Ana Paciente!")
                .contains("Dr. Carlos Médico")
                .contains(trecho);
        verify(emailSender).enviar(eq("ana@teste.com"), eq(assunto), eq(gravada.getValue().getMensagem()));
        verify(lembreteService).registrarEvento(evento); // programa, reprograma ou cancela o lembrete
    }

    @Test
    @DisplayName("evento já processado não grava nem envia de novo")
    void eventoRepetido() {
        ConsultaEvent evento = evento(TipoEventoConsulta.CRIADA);
        when(repository.existsByEventId(evento.eventId())).thenReturn(true);

        assertThat(service.processar(evento)).isFalse();

        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(emailSender, lembreteService);
    }

    @Test
    @DisplayName("evento de prontuário não gera notificação")
    void prontuarioIgnorado() {
        ConsultaEvent evento = evento(TipoEventoConsulta.PRONTUARIO_ATUALIZADO);

        assertThat(service.processar(evento)).isFalse();

        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(emailSender);
    }

    @Test
    @DisplayName("falha no SMTP propaga a exceção para a transação ser desfeita e a mensagem ser tentada de novo")
    void falhaNoEmail() {
        ConsultaEvent evento = evento(TipoEventoConsulta.CRIADA);
        doThrow(new MailSendException("SMTP fora")).when(emailSender).enviar(anyString(), anyString(), anyString());

        assertThatThrownBy(() -> service.processar(evento)).isInstanceOf(MailSendException.class);
    }

    private static ConsultaEvent evento(TipoEventoConsulta tipo) {
        return new ConsultaEvent(UUID.randomUUID(), tipo, 10L, 0L, 3L, "Ana Paciente", "ana@teste.com",
                1L, "Dr. Carlos Médico", LocalDateTime.of(2027, 3, 10, 14, 30), "AGENDADA", Instant.now());
    }
}

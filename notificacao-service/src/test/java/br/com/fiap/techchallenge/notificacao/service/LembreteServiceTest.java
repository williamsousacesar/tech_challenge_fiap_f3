package br.com.fiap.techchallenge.notificacao.service;

import br.com.fiap.techchallenge.notificacao.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.notificacao.messaging.TipoEventoConsulta;
import br.com.fiap.techchallenge.notificacao.model.Lembrete;
import br.com.fiap.techchallenge.notificacao.model.Notificacao;
import br.com.fiap.techchallenge.notificacao.model.StatusLembrete;
import br.com.fiap.techchallenge.notificacao.model.TipoNotificacao;
import br.com.fiap.techchallenge.notificacao.repository.LembreteRepository;
import br.com.fiap.techchallenge.notificacao.repository.NotificacaoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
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

/** Regras do lembrete com o relógio fixo em 01/03/2027 10:00 (horário de São Paulo). */
@ExtendWith(MockitoExtension.class)
class LembreteServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final LocalDateTime AGORA = LocalDateTime.of(2027, 3, 1, 10, 0);
    private static final Instant AGORA_INSTANT = AGORA.atZone(ZONA).toInstant();

    @Mock
    private LembreteRepository lembretes;

    @Mock
    private NotificacaoRepository notificacoes;

    @Mock
    private EmailSender emailSender;

    private LembreteService service;

    @BeforeEach
    void criarServico() {
        service = new LembreteService(lembretes, notificacoes, emailSender, Clock.fixed(AGORA_INSTANT, ZONA));
    }

    @Nested
    @DisplayName("ao receber eventos da consulta")
    class RegistrarEvento {

        @Test
        @DisplayName("criação programa um lembrete pendente")
        void criacaoProgramaLembrete() {
            when(lembretes.findByConsultaId(10L)).thenReturn(Optional.empty());

            service.registrarEvento(evento(TipoEventoConsulta.CRIADA, 0, AGORA.plusDays(3)));

            ArgumentCaptor<Lembrete> salvo = ArgumentCaptor.forClass(Lembrete.class);
            verify(lembretes).save(salvo.capture());
            assertThat(salvo.getValue().getStatus()).isEqualTo(StatusLembrete.PENDENTE);
            assertThat(salvo.getValue().getDataHoraConsulta()).isEqualTo(AGORA.plusDays(3));
        }

        @Test
        @DisplayName("edição com novo horário reprograma: lembrete já enviado volta a ficar pendente")
        void edicaoReprograma() {
            Lembrete lembrete = lembrete(StatusLembrete.PENDENTE, 0, AGORA.plusHours(5));
            lembrete.marcarEnviado(AGORA_INSTANT);
            when(lembretes.findByConsultaId(10L)).thenReturn(Optional.of(lembrete));

            service.registrarEvento(evento(TipoEventoConsulta.ATUALIZADA, 1, AGORA.plusDays(2)));

            assertThat(lembrete.getStatus()).isEqualTo(StatusLembrete.PENDENTE);
            assertThat(lembrete.getDataHoraConsulta()).isEqualTo(AGORA.plusDays(2));
            assertThat(lembrete.getEnviadoEm()).isNull();
            assertThat(lembrete.getVersaoConsulta()).isEqualTo(1);
        }

        @Test
        @DisplayName("edição sem mudar o horário não reenvia um lembrete já enviado")
        void edicaoMesmoHorario() {
            Lembrete lembrete = lembrete(StatusLembrete.PENDENTE, 0, AGORA.plusHours(5));
            lembrete.marcarEnviado(AGORA_INSTANT);
            when(lembretes.findByConsultaId(10L)).thenReturn(Optional.of(lembrete));

            service.registrarEvento(evento(TipoEventoConsulta.ATUALIZADA, 1, AGORA.plusHours(5)));

            assertThat(lembrete.getStatus()).isEqualTo(StatusLembrete.ENVIADO);
        }

        @Test
        @DisplayName("cancelamento invalida o lembrete")
        void cancelamentoInvalida() {
            Lembrete lembrete = lembrete(StatusLembrete.PENDENTE, 0, AGORA.plusHours(5));
            when(lembretes.findByConsultaId(10L)).thenReturn(Optional.of(lembrete));

            service.registrarEvento(evento(TipoEventoConsulta.CANCELADA, 1, AGORA.plusHours(5)));

            assertThat(lembrete.getStatus()).isEqualTo(StatusLembrete.CANCELADO);
        }

        @Test
        @DisplayName("cancelamento que chega antes da criação já registra o lembrete como cancelado")
        void cancelamentoAntesDaCriacao() {
            when(lembretes.findByConsultaId(10L)).thenReturn(Optional.empty());

            service.registrarEvento(evento(TipoEventoConsulta.CANCELADA, 1, AGORA.plusHours(5)));

            ArgumentCaptor<Lembrete> salvo = ArgumentCaptor.forClass(Lembrete.class);
            verify(lembretes).save(salvo.capture());
            assertThat(salvo.getValue().getStatus()).isEqualTo(StatusLembrete.CANCELADO);
        }

        @Test
        @DisplayName("evento mais antigo que o já aplicado (fora de ordem) é ignorado")
        void eventoForaDeOrdem() {
            Lembrete cancelado = lembrete(StatusLembrete.CANCELADO, 1, AGORA.plusHours(5));
            when(lembretes.findByConsultaId(10L)).thenReturn(Optional.of(cancelado));

            service.registrarEvento(evento(TipoEventoConsulta.CRIADA, 0, AGORA.plusHours(5)));

            assertThat(cancelado.getStatus()).isEqualTo(StatusLembrete.CANCELADO);
            verify(lembretes, never()).save(any());
        }
    }

    @Nested
    @DisplayName("ao enviar")
    class Enviar {

        @Test
        @DisplayName("a janela vai de agora até agora + 24 h, calculada pelo relógio injetado")
        void janelaDe24h() {
            when(lembretes.findIdsNaJanela(StatusLembrete.PENDENTE, AGORA, AGORA.plusHours(24)))
                    .thenReturn(List.of(7L));

            assertThat(service.pendentesNaJanela(Duration.ofHours(24))).containsExactly(7L);
        }

        @Test
        @DisplayName("envia o e-mail, grava a notificação LEMBRETE e marca o lembrete como enviado")
        void enviaLembrete() {
            Lembrete lembrete = lembrete(StatusLembrete.PENDENTE, 0, LocalDateTime.of(2027, 3, 2, 9, 30));
            when(lembretes.findParaEnvio(1L)).thenReturn(Optional.of(lembrete));

            assertThat(service.enviar(1L)).isTrue();

            ArgumentCaptor<Notificacao> gravada = ArgumentCaptor.forClass(Notificacao.class);
            verify(notificacoes).saveAndFlush(gravada.capture());
            assertThat(gravada.getValue().getTipo()).isEqualTo(TipoNotificacao.LEMBRETE);
            assertThat(gravada.getValue().getEventId()).isEqualTo(LembreteService.idDoLembrete(lembrete));
            assertThat(gravada.getValue().getMensagem())
                    .contains("Lembrete: você tem consulta com Dr. Carlos Médico em 02/03/2027 às 09:30.");
            verify(emailSender).enviar(eq("ana@teste.com"), eq("Lembrete de consulta"), anyString());
            assertThat(lembrete.getStatus()).isEqualTo(StatusLembrete.ENVIADO);
            assertThat(lembrete.getEnviadoEm()).isEqualTo(AGORA_INSTANT);
        }

        @Test
        @DisplayName("lembrete que não está mais pendente (enviado ou cancelado) não é enviado")
        void naoPendente() {
            Lembrete cancelado = lembrete(StatusLembrete.CANCELADO, 1, AGORA.plusHours(5));
            when(lembretes.findParaEnvio(1L)).thenReturn(Optional.of(cancelado));

            assertThat(service.enviar(1L)).isFalse();

            verifyNoInteractions(notificacoes, emailSender);
        }

        @Test
        @DisplayName("falha no SMTP propaga a exceção e o lembrete continua pendente")
        void falhaNoEmail() {
            Lembrete lembrete = lembrete(StatusLembrete.PENDENTE, 0, AGORA.plusHours(5));
            when(lembretes.findParaEnvio(1L)).thenReturn(Optional.of(lembrete));
            doThrow(new MailSendException("SMTP fora")).when(emailSender).enviar(anyString(), anyString(), anyString());

            assertThatThrownBy(() -> service.enviar(1L)).isInstanceOf(MailSendException.class);

            assertThat(lembrete.getStatus()).isEqualTo(StatusLembrete.PENDENTE);
        }

        @Test
        @DisplayName("o id do lembrete muda quando o horário da consulta muda")
        void idPorHorario() {
            UUID antes = LembreteService.idDoLembrete(lembrete(StatusLembrete.PENDENTE, 0, AGORA.plusHours(5)));
            UUID mesmo = LembreteService.idDoLembrete(lembrete(StatusLembrete.PENDENTE, 1, AGORA.plusHours(5)));
            UUID depois = LembreteService.idDoLembrete(lembrete(StatusLembrete.PENDENTE, 1, AGORA.plusHours(6)));

            assertThat(mesmo).isEqualTo(antes);
            assertThat(depois).isNotEqualTo(antes);
        }
    }

    private static Lembrete lembrete(StatusLembrete status, long versao, LocalDateTime dataHora) {
        return new Lembrete(10L, 3L, "Ana Paciente", "ana@teste.com", "Dr. Carlos Médico", dataHora,
                status, versao, AGORA_INSTANT);
    }

    private static ConsultaEvent evento(TipoEventoConsulta tipo, long versao, LocalDateTime dataHora) {
        return new ConsultaEvent(UUID.randomUUID(), tipo, 10L, versao, 3L, "Ana Paciente", "ana@teste.com",
                1L, "Dr. Carlos Médico", dataHora, "AGENDADA", AGORA_INSTANT);
    }
}

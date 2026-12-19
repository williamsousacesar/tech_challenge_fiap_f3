package br.com.fiap.techchallenge.notificacao.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;

import java.time.Duration;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LembreteSchedulerTest {

    @Mock
    private LembreteService lembreteService;

    @Test
    @DisplayName("a falha de um lembrete não impede o envio dos demais")
    void falhaIsolada() {
        LembreteScheduler scheduler = new LembreteScheduler(lembreteService, Duration.ofHours(24));
        when(lembreteService.pendentesNaJanela(Duration.ofHours(24))).thenReturn(List.of(1L, 2L, 3L));
        when(lembreteService.enviar(1L)).thenReturn(true);
        when(lembreteService.enviar(2L)).thenThrow(new MailSendException("SMTP fora"));
        when(lembreteService.enviar(3L)).thenReturn(true);

        scheduler.enviarLembretes();

        verify(lembreteService).enviar(3L);
    }

    @Test
    @DisplayName("sem lembretes na janela, não tenta enviar nada")
    void semPendentes() {
        LembreteScheduler scheduler = new LembreteScheduler(lembreteService, Duration.ofHours(24));
        when(lembreteService.pendentesNaJanela(Duration.ofHours(24))).thenReturn(List.of());

        scheduler.enviarLembretes();

        verify(lembreteService).pendentesNaJanela(Duration.ofHours(24));
        verifyNoMoreInteractions(lembreteService);
    }
}

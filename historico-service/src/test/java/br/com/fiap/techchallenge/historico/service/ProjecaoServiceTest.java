package br.com.fiap.techchallenge.historico.service;

import br.com.fiap.techchallenge.historico.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.historico.messaging.TipoEventoConsulta;
import br.com.fiap.techchallenge.historico.model.ConsultaHistorico;
import br.com.fiap.techchallenge.historico.model.StatusConsulta;
import br.com.fiap.techchallenge.historico.repository.ConsultaHistoricoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjecaoServiceTest {

    private static final Instant AGORA = Instant.parse("2027-03-01T12:00:00Z");
    private static final LocalDateTime HORARIO = LocalDateTime.of(2027, 3, 10, 14, 30);

    @Mock
    private ConsultaHistoricoRepository repository;

    private ProjecaoService service;

    @BeforeEach
    void criarServico() {
        service = new ProjecaoService(repository, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("primeiro evento da consulta cria a linha do histórico")
    void criaLinha() {
        when(repository.findParaAtualizar(10L)).thenReturn(Optional.empty());

        assertThat(service.aplicar(evento(TipoEventoConsulta.CRIADA, 0, HORARIO, StatusConsulta.AGENDADA, null)))
                .isTrue();

        ConsultaHistorico salvo = salvo();
        assertThat(salvo.isNew()).isTrue(); // será um INSERT
        assertThat(salvo.getVersao()).isZero();
        assertThat(salvo.getDataHora()).isEqualTo(HORARIO);
        assertThat(salvo.getStatus()).isEqualTo(StatusConsulta.AGENDADA);
        assertThat(salvo.getMedicoNome()).isEqualTo("Dra. Carla Mendes");
        assertThat(salvo.getAtualizadoEm()).isEqualTo(AGORA);
    }

    @Test
    @DisplayName("evento mais novo atualiza a linha existente (upsert)")
    void atualizaLinha() {
        ConsultaHistorico existente = historico(0, HORARIO);
        when(repository.findParaAtualizar(10L)).thenReturn(Optional.of(existente));

        service.aplicar(evento(TipoEventoConsulta.ATUALIZADA, 1, HORARIO.plusDays(1), StatusConsulta.AGENDADA, null));

        assertThat(existente.getVersao()).isEqualTo(1);
        assertThat(existente.getDataHora()).isEqualTo(HORARIO.plusDays(1));
    }

    @Test
    @DisplayName("evento atrasado (versão menor) não sobrescreve o estado atual")
    void eventoAtrasado() {
        ConsultaHistorico existente = historico(2, HORARIO);
        when(repository.findParaAtualizar(10L)).thenReturn(Optional.of(existente));

        assertThat(service.aplicar(evento(TipoEventoConsulta.ATUALIZADA, 1, HORARIO.minusDays(5),
                StatusConsulta.AGENDADA, null))).isFalse();

        assertThat(existente.getVersao()).isEqualTo(2);
        assertThat(existente.getDataHora()).isEqualTo(HORARIO);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("evento repetido (mesma versão) é ignorado: idempotência")
    void eventoRepetido() {
        ConsultaHistorico existente = historico(1, HORARIO);
        when(repository.findParaAtualizar(10L)).thenReturn(Optional.of(existente));

        assertThat(service.aplicar(evento(TipoEventoConsulta.ATUALIZADA, 1, HORARIO, StatusConsulta.AGENDADA, null)))
                .isFalse();

        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("evento de prontuário registra o prontuário")
    void registraProntuario() {
        ConsultaHistorico existente = historico(0, HORARIO);
        when(repository.findParaAtualizar(10L)).thenReturn(Optional.of(existente));

        service.aplicar(evento(TipoEventoConsulta.PRONTUARIO_ATUALIZADO, 1, HORARIO, StatusConsulta.AGENDADA,
                "Paciente estável."));

        assertThat(existente.getProntuario()).isEqualTo("Paciente estável.");
        assertThat(existente.getProntuarioVersao()).isEqualTo(1);
    }

    @Test
    @DisplayName("edição posterior (sem prontuário no evento) não apaga o prontuário")
    void edicaoNaoApagaProntuario() {
        ConsultaHistorico existente = historico(0, HORARIO);
        existente.aplicarProntuario(1, "Paciente estável.", UUID.randomUUID(), AGORA);
        when(repository.findParaAtualizar(10L)).thenReturn(Optional.of(existente));

        service.aplicar(evento(TipoEventoConsulta.CANCELADA, 2, HORARIO, StatusConsulta.CANCELADA, null));

        assertThat(existente.getStatus()).isEqualTo(StatusConsulta.CANCELADA);
        assertThat(existente.getProntuario()).isEqualTo("Paciente estável.");
    }

    @Test
    @DisplayName("prontuário que chega depois de um evento mais novo ainda é registrado, sem voltar os outros dados")
    void prontuarioAtrasado() {
        ConsultaHistorico existente = historico(3, HORARIO.plusDays(2)); // já está na versão 3
        when(repository.findParaAtualizar(10L)).thenReturn(Optional.of(existente));

        assertThat(service.aplicar(evento(TipoEventoConsulta.PRONTUARIO_ATUALIZADO, 2, HORARIO,
                StatusConsulta.AGENDADA, "Retorno em 30 dias."))).isTrue();

        assertThat(existente.getProntuario()).isEqualTo("Retorno em 30 dias.");
        assertThat(existente.getVersao()).isEqualTo(3);
        assertThat(existente.getDataHora()).isEqualTo(HORARIO.plusDays(2));
    }

    @Test
    @DisplayName("prontuário mais antigo que o já salvo é descartado")
    void prontuarioAntigoDescartado() {
        ConsultaHistorico existente = historico(3, HORARIO);
        existente.aplicarProntuario(3, "Versão nova.", UUID.randomUUID(), AGORA);
        when(repository.findParaAtualizar(10L)).thenReturn(Optional.of(existente));

        assertThat(service.aplicar(evento(TipoEventoConsulta.PRONTUARIO_ATUALIZADO, 2, HORARIO,
                StatusConsulta.AGENDADA, "Versão velha."))).isFalse();

        assertThat(existente.getProntuario()).isEqualTo("Versão nova.");
    }

    private ConsultaHistorico salvo() {
        ArgumentCaptor<ConsultaHistorico> captor = ArgumentCaptor.forClass(ConsultaHistorico.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    private static ConsultaHistorico historico(long versao, LocalDateTime dataHora) {
        ConsultaHistorico historico = ConsultaHistorico.nova(10L);
        historico.aplicarDados(versao, 3L, "Ana Souza", 1L, "Dra. Carla Mendes", dataHora,
                StatusConsulta.AGENDADA, UUID.randomUUID(), AGORA);
        return historico;
    }

    private static ConsultaEvent evento(TipoEventoConsulta tipo, long versao, LocalDateTime dataHora,
                                        StatusConsulta status, String prontuario) {
        return new ConsultaEvent(UUID.randomUUID(), tipo, 10L, versao, 3L, "Ana Souza", 1L, "Dra. Carla Mendes",
                dataHora, status, prontuario, AGORA);
    }
}

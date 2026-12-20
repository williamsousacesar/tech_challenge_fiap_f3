package br.com.fiap.techchallenge.historico.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Uma consulta como o histórico a enxerga: o estado mais recente, montado a partir dos eventos.
 *
 * <p>O id é o mesmo da consulta no agendamento (não é gerado aqui), o que permite o upsert:
 * o primeiro evento de uma consulta cria a linha e os seguintes a atualizam.
 */
@Entity
@Table(name = "consulta_historico")
public class ConsultaHistorico implements Persistable<Long> {

    @Id
    @Column(name = "consulta_id")
    private Long consultaId;

    @Column(name = "paciente_id", nullable = false)
    private Long pacienteId;

    @Column(name = "paciente_nome", nullable = false)
    private String pacienteNome;

    @Column(name = "medico_id", nullable = false)
    private Long medicoId;

    @Column(name = "medico_nome", nullable = false)
    private String medicoNome;

    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusConsulta status;

    @Column(columnDefinition = "TEXT")
    private String prontuario;

    /** Versão da consulta no último evento aplicado aos dados gerais. */
    @Column(nullable = false)
    private long versao;

    /** Versão da consulta no último evento de prontuário aplicado (null: ainda sem prontuário). */
    @Column(name = "prontuario_versao")
    private Long prontuarioVersao;

    @Column(name = "ultimo_evento_id", nullable = false)
    private UUID ultimoEventoId;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Transient
    private boolean nova;

    protected ConsultaHistorico() {
        // exigido pelo JPA
    }

    /** Linha nova, criada pelo primeiro evento recebido da consulta (qualquer que seja o tipo). */
    public static ConsultaHistorico nova(Long consultaId) {
        ConsultaHistorico historico = new ConsultaHistorico();
        historico.consultaId = consultaId;
        historico.versao = -1; // qualquer evento (a partir da versão 0) é mais novo
        historico.nova = true;
        return historico;
    }

    /** Copia os dados gerais da consulta (paciente, médico, horário, status) do evento. */
    public void aplicarDados(long versao, Long pacienteId, String pacienteNome, Long medicoId, String medicoNome,
                             LocalDateTime dataHora, StatusConsulta status, UUID eventId, Instant agora) {
        this.versao = versao;
        this.pacienteId = pacienteId;
        this.pacienteNome = pacienteNome;
        this.medicoId = medicoId;
        this.medicoNome = medicoNome;
        this.dataHora = dataHora;
        this.status = status;
        this.ultimoEventoId = eventId;
        this.atualizadoEm = agora;
    }

    /** Registra o prontuário trazido por um evento PRONTUARIO_ATUALIZADO. */
    public void aplicarProntuario(long versao, String prontuario, UUID eventId, Instant agora) {
        this.prontuarioVersao = versao;
        this.prontuario = prontuario;
        this.ultimoEventoId = eventId;
        this.atualizadoEm = agora;
    }

    /**
     * Linha criada nesta transação. Para o Spring Data, faz o {@code save} usar INSERT (persist) em vez de
     * merge: se outra transação inseriu a mesma consulta ao mesmo tempo, a chave primária barra a segunda,
     * o retry do listener tenta de novo e aí a regra de versão é aplicada sobre a linha existente.
     */
    @Override
    public boolean isNew() {
        return nova;
    }

    @PostLoad
    @PostPersist
    void marcarComoExistente() {
        this.nova = false;
    }

    @Override
    public Long getId() {
        return consultaId;
    }

    public Long getConsultaId() {
        return consultaId;
    }

    public Long getPacienteId() {
        return pacienteId;
    }

    public String getPacienteNome() {
        return pacienteNome;
    }

    public Long getMedicoId() {
        return medicoId;
    }

    public String getMedicoNome() {
        return medicoNome;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    public StatusConsulta getStatus() {
        return status;
    }

    public String getProntuario() {
        return prontuario;
    }

    public long getVersao() {
        return versao;
    }

    public Long getProntuarioVersao() {
        return prontuarioVersao;
    }

    public UUID getUltimoEventoId() {
        return ultimoEventoId;
    }

    public Instant getAtualizadoEm() {
        return atualizadoEm;
    }
}

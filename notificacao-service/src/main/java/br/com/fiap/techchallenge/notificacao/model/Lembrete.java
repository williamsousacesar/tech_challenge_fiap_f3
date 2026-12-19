package br.com.fiap.techchallenge.notificacao.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Lembrete de uma consulta, enviado automaticamente 24 h antes do horário.
 *
 * <p>É mantido a partir dos eventos do agendamento: a criação programa o lembrete, a edição
 * o reprograma para o novo horário e o cancelamento o invalida.
 */
@Entity
@Table(name = "lembrete")
public class Lembrete {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "consulta_id", nullable = false, unique = true, updatable = false)
    private Long consultaId;

    @Column(name = "paciente_id", nullable = false)
    private Long pacienteId;

    @Column(name = "paciente_nome", nullable = false)
    private String pacienteNome;

    @Column(nullable = false)
    private String destinatario;

    @Column(name = "medico_nome", nullable = false)
    private String medicoNome;

    @Column(name = "data_hora_consulta", nullable = false)
    private LocalDateTime dataHoraConsulta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusLembrete status;

    /** Versão da consulta no último evento aplicado. */
    @Column(name = "versao_consulta", nullable = false)
    private long versaoConsulta;

    @Column(name = "enviado_em")
    private Instant enviadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected Lembrete() {
        // exigido pelo JPA
    }

    public Lembrete(Long consultaId, Long pacienteId, String pacienteNome, String destinatario, String medicoNome,
                    LocalDateTime dataHoraConsulta, StatusLembrete status, long versaoConsulta, Instant agora) {
        this.consultaId = consultaId;
        this.pacienteId = pacienteId;
        this.pacienteNome = pacienteNome;
        this.destinatario = destinatario;
        this.medicoNome = medicoNome;
        this.dataHoraConsulta = dataHoraConsulta;
        this.status = status;
        this.versaoConsulta = versaoConsulta;
        this.atualizadoEm = agora;
    }

    /**
     * Aplica uma edição da consulta. Se o horário mudou, o lembrete volta a ficar pendente
     * (mesmo que o do horário antigo já tenha saído). Lembrete cancelado continua cancelado.
     */
    public void reprogramar(Long pacienteId, String pacienteNome, String destinatario, String medicoNome,
                            LocalDateTime novaDataHora, long versao, Instant agora) {
        boolean horarioMudou = !novaDataHora.equals(this.dataHoraConsulta);
        this.pacienteId = pacienteId;
        this.pacienteNome = pacienteNome;
        this.destinatario = destinatario;
        this.medicoNome = medicoNome;
        this.dataHoraConsulta = novaDataHora;
        this.versaoConsulta = versao;
        this.atualizadoEm = agora;
        if (horarioMudou && status == StatusLembrete.ENVIADO) {
            this.status = StatusLembrete.PENDENTE;
            this.enviadoEm = null;
        }
    }

    /** A consulta foi cancelada: o lembrete não sai mais. */
    public void cancelar(long versao, Instant agora) {
        this.status = StatusLembrete.CANCELADO;
        this.versaoConsulta = versao;
        this.atualizadoEm = agora;
    }

    public void marcarEnviado(Instant agora) {
        this.status = StatusLembrete.ENVIADO;
        this.enviadoEm = agora;
        this.atualizadoEm = agora;
    }

    public Long getId() {
        return id;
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

    public String getDestinatario() {
        return destinatario;
    }

    public String getMedicoNome() {
        return medicoNome;
    }

    public LocalDateTime getDataHoraConsulta() {
        return dataHoraConsulta;
    }

    public StatusLembrete getStatus() {
        return status;
    }

    public long getVersaoConsulta() {
        return versaoConsulta;
    }

    public Instant getEnviadoEm() {
        return enviadoEm;
    }
}

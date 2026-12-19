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
import java.util.UUID;

/** Notificação enviada ao paciente: aviso imediato de um evento de consulta ou lembrete automático. */
@Entity
@Table(name = "notificacao")
public class Notificacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id do evento que originou a notificação; único no banco (idempotência). */
    @Column(name = "event_id", nullable = false, unique = true, updatable = false)
    private UUID eventId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private TipoNotificacao tipo;

    @Column(name = "consulta_id", nullable = false, updatable = false)
    private Long consultaId;

    @Column(name = "paciente_id", nullable = false, updatable = false)
    private Long pacienteId;

    @Column(nullable = false, updatable = false)
    private String destinatario;

    @Column(nullable = false, length = 200, updatable = false)
    private String assunto;

    @Column(nullable = false, columnDefinition = "TEXT", updatable = false)
    private String mensagem;

    @Column(name = "data_hora_consulta", nullable = false, updatable = false)
    private LocalDateTime dataHoraConsulta;

    @Column(name = "enviada_em", nullable = false, updatable = false)
    private Instant enviadaEm;

    protected Notificacao() {
        // exigido pelo JPA
    }

    public Notificacao(UUID eventId, TipoNotificacao tipo, Long consultaId, Long pacienteId,
                       String destinatario, String assunto, String mensagem, LocalDateTime dataHoraConsulta,
                       Instant enviadaEm) {
        this.eventId = eventId;
        this.tipo = tipo;
        this.consultaId = consultaId;
        this.pacienteId = pacienteId;
        this.destinatario = destinatario;
        this.assunto = assunto;
        this.mensagem = mensagem;
        this.dataHoraConsulta = dataHoraConsulta;
        this.enviadaEm = enviadaEm;
    }

    public Long getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public TipoNotificacao getTipo() {
        return tipo;
    }

    public Long getConsultaId() {
        return consultaId;
    }

    public Long getPacienteId() {
        return pacienteId;
    }

    public String getDestinatario() {
        return destinatario;
    }

    public String getAssunto() {
        return assunto;
    }

    public String getMensagem() {
        return mensagem;
    }

    public LocalDateTime getDataHoraConsulta() {
        return dataHoraConsulta;
    }

    public Instant getEnviadaEm() {
        return enviadaEm;
    }
}

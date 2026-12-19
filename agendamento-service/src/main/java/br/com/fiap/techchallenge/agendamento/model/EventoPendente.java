package br.com.fiap.techchallenge.agendamento.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Evento de consulta que ficou guardado porque o RabbitMQ não o confirmou.
 * É uma "caixa de saída" (outbox simplificado): o {@code ReenvioEventosJob} tenta reenviar depois.
 */
@Entity
@Table(name = "evento_pendente")
public class EventoPendente {

    private static final int TAMANHO_MAXIMO_ERRO = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(nullable = false, length = 40)
    private String tipo;

    @Column(name = "consulta_id", nullable = false)
    private Long consultaId;

    /** O ConsultaEvent completo em JSON, pronto para ser reenviado. */
    @Column(nullable = false, columnDefinition = "text")
    private String payload;

    @Column(nullable = false)
    private int tentativas;

    @Column(name = "ultimo_erro", length = TAMANHO_MAXIMO_ERRO)
    private String ultimoErro;

    @CreationTimestamp
    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @UpdateTimestamp
    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    /** Construtor exigido pelo JPA. */
    protected EventoPendente() {
    }

    public EventoPendente(UUID eventId, String tipo, Long consultaId, String payload, String erro) {
        this.eventId = eventId;
        this.tipo = tipo;
        this.consultaId = consultaId;
        this.payload = payload;
        this.ultimoErro = resumir(erro);
    }

    /** Registra mais uma tentativa de reenvio que falhou. */
    public void registrarFalha(String erro) {
        this.tentativas++;
        this.ultimoErro = resumir(erro);
    }

    private static String resumir(String erro) {
        if (erro == null || erro.length() <= TAMANHO_MAXIMO_ERRO) {
            return erro;
        }
        return erro.substring(0, TAMANHO_MAXIMO_ERRO);
    }

    public Long getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getTipo() {
        return tipo;
    }

    public Long getConsultaId() {
        return consultaId;
    }

    public String getPayload() {
        return payload;
    }

    public int getTentativas() {
        return tentativas;
    }

    public String getUltimoErro() {
        return ultimoErro;
    }

    public LocalDateTime getCriadoEm() {
        return criadoEm;
    }
}

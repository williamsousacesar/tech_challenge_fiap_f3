package br.com.fiap.techchallenge.notificacao.service;

import br.com.fiap.techchallenge.notificacao.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.notificacao.model.Notificacao;
import br.com.fiap.techchallenge.notificacao.repository.NotificacaoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.UUID;

/** Transforma um evento de consulta em uma notificação gravada no banco e enviada por e-mail. */
@Service
public class NotificacaoService {

    private static final Logger log = LoggerFactory.getLogger(NotificacaoService.class);
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    private final NotificacaoRepository repository;
    private final EmailSender emailSender;

    public NotificacaoService(NotificacaoRepository repository, EmailSender emailSender) {
        this.repository = repository;
        this.emailSender = emailSender;
    }

    @Transactional(readOnly = true)
    public boolean jaProcessado(UUID eventId) {
        return repository.existsByEventId(eventId);
    }

    /**
     * Processa o evento uma única vez.
     *
     * <p>Grava a notificação e envia o e-mail na mesma transação: se o envio falhar, o registro
     * é desfeito e a mensagem pode ser tentada de novo sem deixar uma notificação "enviada" que não saiu.
     *
     * @return {@code true} se uma notificação foi enviada; {@code false} se o evento foi ignorado
     *         (repetido ou sem aviso ao paciente)
     */
    @Transactional
    public boolean processar(ConsultaEvent evento) {
        if (repository.existsByEventId(evento.eventId())) {
            log.info("Evento {} já processado; mensagem repetida ignorada", evento.eventId());
            return false;
        }

        String assunto;
        String texto;
        String quando = evento.dataHora().format(DATA_HORA);
        switch (evento.tipo()) {
            case CRIADA -> {
                assunto = "Consulta agendada";
                texto = "Sua consulta com %s foi agendada para %s.".formatted(evento.medicoNome(), quando);
            }
            case ATUALIZADA -> {
                assunto = "Consulta alterada";
                texto = "Sua consulta com %s foi alterada. Novo horário: %s.".formatted(evento.medicoNome(), quando);
            }
            case CANCELADA -> {
                assunto = "Consulta cancelada";
                texto = "Sua consulta com %s marcada para %s foi cancelada.".formatted(evento.medicoNome(), quando);
            }
            default -> {
                // Prontuário não gera aviso (e nem deveria chegar aqui: a fila não está ligada a essa routing key).
                log.warn("Evento {} do tipo {} não gera notificação; ignorado", evento.eventId(), evento.tipo());
                return false;
            }
        }
        String mensagem = """
                Olá, %s!

                %s

                Em caso de dúvida, entre em contato com o hospital.""".formatted(evento.pacienteNome(), texto);

        // saveAndFlush: se outro consumidor gravou o mesmo eventId ao mesmo tempo,
        // a restrição única do banco falha aqui, antes do e-mail sair.
        repository.saveAndFlush(new Notificacao(evento.eventId(), evento.tipo(), evento.consultaId(),
                evento.pacienteId(), evento.pacienteEmail(), assunto, mensagem, evento.dataHora()));
        emailSender.enviar(evento.pacienteEmail(), assunto, mensagem);

        log.info("Notificação enviada: tipo={}, consultaId={}, eventId={}",
                evento.tipo(), evento.consultaId(), evento.eventId());
        return true;
    }
}

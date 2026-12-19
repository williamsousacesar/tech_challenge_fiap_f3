package br.com.fiap.techchallenge.notificacao.service;

import br.com.fiap.techchallenge.notificacao.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.notificacao.messaging.TipoEventoConsulta;
import br.com.fiap.techchallenge.notificacao.model.Notificacao;
import br.com.fiap.techchallenge.notificacao.model.TipoNotificacao;
import br.com.fiap.techchallenge.notificacao.repository.NotificacaoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Transforma um evento de consulta em um aviso imediato ao paciente (gravado no banco e enviado por e-mail)
 * e mantém o lembrete de 24 h antes em dia.
 */
@Service
public class NotificacaoService {

    private static final Logger log = LoggerFactory.getLogger(NotificacaoService.class);

    private final NotificacaoRepository repository;
    private final EmailSender emailSender;
    private final LembreteService lembreteService;
    private final Clock clock;

    public NotificacaoService(NotificacaoRepository repository, EmailSender emailSender,
                              LembreteService lembreteService, Clock clock) {
        this.repository = repository;
        this.emailSender = emailSender;
        this.lembreteService = lembreteService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public boolean jaProcessado(UUID eventId) {
        return repository.existsByEventId(eventId);
    }

    /**
     * Processa o evento uma única vez.
     *
     * <p>Grava a notificação, atualiza o lembrete e envia o e-mail na mesma transação: se o envio falhar,
     * tudo é desfeito e a mensagem pode ser tentada de novo sem deixar uma notificação "enviada" que não saiu.
     *
     * @return {@code true} se uma notificação foi enviada; {@code false} se o evento foi ignorado
     *         (repetido ou sem aviso ao paciente)
     */
    @Transactional
    public boolean processar(ConsultaEvent evento) {
        if (evento.tipo() == TipoEventoConsulta.PRONTUARIO_ATUALIZADO) {
            // Não deveria chegar aqui: a fila não está ligada a essa routing key.
            log.warn("Evento {} do tipo {} não gera notificação; ignorado", evento.eventId(), evento.tipo());
            return false;
        }
        if (repository.existsByEventId(evento.eventId())) {
            log.info("Evento {} já processado; mensagem repetida ignorada", evento.eventId());
            return false;
        }

        String quando = MensagemEmail.dataHora(evento.dataHora());
        String assunto;
        String texto;
        switch (evento.tipo()) {
            case CRIADA -> {
                assunto = "Consulta agendada";
                texto = "Sua consulta com %s foi agendada para %s.".formatted(evento.medicoNome(), quando);
            }
            case ATUALIZADA -> {
                assunto = "Consulta alterada";
                texto = "Sua consulta com %s foi alterada. Novo horário: %s.".formatted(evento.medicoNome(), quando);
            }
            default -> {
                assunto = "Consulta cancelada";
                texto = "Sua consulta com %s marcada para %s foi cancelada.".formatted(evento.medicoNome(), quando);
            }
        }
        String mensagem = MensagemEmail.corpo(evento.pacienteNome(), texto);

        // saveAndFlush: se outro consumidor gravou o mesmo eventId ao mesmo tempo,
        // a restrição única do banco falha aqui, antes do e-mail sair.
        repository.saveAndFlush(new Notificacao(evento.eventId(), TipoNotificacao.de(evento.tipo()),
                evento.consultaId(), evento.pacienteId(), evento.pacienteEmail(), assunto, mensagem,
                evento.dataHora(), clock.instant()));
        lembreteService.registrarEvento(evento);
        emailSender.enviar(evento.pacienteEmail(), assunto, mensagem);

        log.info("Notificação enviada: tipo={}, consultaId={}, eventId={}",
                evento.tipo(), evento.consultaId(), evento.eventId());
        return true;
    }
}

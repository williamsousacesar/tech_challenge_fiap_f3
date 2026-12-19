package br.com.fiap.techchallenge.notificacao.service;

import br.com.fiap.techchallenge.notificacao.messaging.ConsultaEvent;
import br.com.fiap.techchallenge.notificacao.model.Lembrete;
import br.com.fiap.techchallenge.notificacao.model.Notificacao;
import br.com.fiap.techchallenge.notificacao.model.StatusLembrete;
import br.com.fiap.techchallenge.notificacao.model.TipoNotificacao;
import br.com.fiap.techchallenge.notificacao.repository.LembreteRepository;
import br.com.fiap.techchallenge.notificacao.repository.NotificacaoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Programa, reprograma, invalida e envia os lembretes de consulta.
 *
 * <p>O {@link Clock} é injetado (em vez de chamar {@code LocalDateTime.now()} direto) para que os testes
 * possam fixar "agora" e verificar a janela de 24 h sem esperar o tempo passar.
 */
@Service
public class LembreteService {

    private static final Logger log = LoggerFactory.getLogger(LembreteService.class);

    private final LembreteRepository lembretes;
    private final NotificacaoRepository notificacoes;
    private final EmailSender emailSender;
    private final Clock clock;

    public LembreteService(LembreteRepository lembretes, NotificacaoRepository notificacoes,
                           EmailSender emailSender, Clock clock) {
        this.lembretes = lembretes;
        this.notificacoes = notificacoes;
        this.emailSender = emailSender;
        this.clock = clock;
    }

    /**
     * Atualiza o lembrete da consulta conforme o evento recebido:
     * criação programa, edição reprograma para o novo horário e cancelamento invalida.
     * Eventos com versão menor que a já aplicada chegaram fora de ordem e são descartados.
     */
    @Transactional
    public void registrarEvento(ConsultaEvent evento) {
        long versao = evento.versao() == null ? 0 : evento.versao();
        Instant agora = clock.instant();
        Optional<Lembrete> existente = lembretes.findByConsultaId(evento.consultaId());

        if (existente.isPresent() && existente.get().getVersaoConsulta() > versao) {
            log.info("Evento {} (versão {}) mais antigo que o lembrete da consulta {} (versão {}); ignorado",
                    evento.eventId(), versao, evento.consultaId(), existente.get().getVersaoConsulta());
            return;
        }

        switch (evento.tipo()) {
            case CRIADA, ATUALIZADA -> existente.ifPresentOrElse(
                    lembrete -> lembrete.reprogramar(evento.pacienteId(), evento.pacienteNome(),
                            evento.pacienteEmail(), evento.medicoNome(), evento.dataHora(), versao, agora),
                    () -> lembretes.save(novoLembrete(evento, StatusLembrete.PENDENTE, versao, agora)));
            case CANCELADA -> existente.ifPresentOrElse(
                    lembrete -> lembrete.cancelar(versao, agora),
                    // Cancelamento chegou antes da criação: já nasce cancelado e a criação atrasada será ignorada.
                    () -> lembretes.save(novoLembrete(evento, StatusLembrete.CANCELADO, versao, agora)));
            default -> {
                // prontuário não afeta o lembrete
            }
        }
    }

    /** Ids dos lembretes pendentes cuja consulta acontece entre agora e agora + antecedência. */
    @Transactional(readOnly = true)
    public List<Long> pendentesNaJanela(Duration antecedencia) {
        LocalDateTime agora = LocalDateTime.now(clock);
        return lembretes.findIdsNaJanela(StatusLembrete.PENDENTE, agora, agora.plus(antecedencia));
    }

    /**
     * Envia um lembrete, se ele ainda estiver pendente.
     *
     * <p>A linha é travada durante a transação e a notificação usa um id derivado da consulta e do horário:
     * o mesmo lembrete nunca sai duas vezes, nem com duas instâncias do serviço rodando o job.
     * Se o SMTP falhar, nada é gravado e o lembrete continua pendente para a próxima execução.
     *
     * @return {@code true} se o e-mail foi enviado
     */
    @Transactional
    public boolean enviar(Long lembreteId) {
        Lembrete lembrete = lembretes.findParaEnvio(lembreteId).orElse(null);
        if (lembrete == null || lembrete.getStatus() != StatusLembrete.PENDENTE) {
            return false; // já enviado ou cancelado por outra transação
        }
        Instant agora = clock.instant();
        UUID idNotificacao = idDoLembrete(lembrete);
        if (notificacoes.existsByEventId(idNotificacao)) {
            lembrete.marcarEnviado(agora);
            return false;
        }

        String assunto = "Lembrete de consulta";
        String mensagem = MensagemEmail.corpo(lembrete.getPacienteNome(),
                "Lembrete: você tem consulta com %s em %s.".formatted(
                        lembrete.getMedicoNome(), MensagemEmail.dataHora(lembrete.getDataHoraConsulta())));

        notificacoes.saveAndFlush(new Notificacao(idNotificacao, TipoNotificacao.LEMBRETE, lembrete.getConsultaId(),
                lembrete.getPacienteId(), lembrete.getDestinatario(), assunto, mensagem,
                lembrete.getDataHoraConsulta(), agora));
        emailSender.enviar(lembrete.getDestinatario(), assunto, mensagem);
        lembrete.marcarEnviado(agora);

        log.info("Lembrete enviado: consultaId={}, dataHora={}", lembrete.getConsultaId(), lembrete.getDataHoraConsulta());
        return true;
    }

    /** Mesmo id para a mesma consulta no mesmo horário; um novo horário gera um novo lembrete. */
    static UUID idDoLembrete(Lembrete lembrete) {
        String chave = "lembrete:" + lembrete.getConsultaId() + ":" + lembrete.getDataHoraConsulta();
        return UUID.nameUUIDFromBytes(chave.getBytes(StandardCharsets.UTF_8));
    }

    private static Lembrete novoLembrete(ConsultaEvent evento, StatusLembrete status, long versao, Instant agora) {
        return new Lembrete(evento.consultaId(), evento.pacienteId(), evento.pacienteNome(), evento.pacienteEmail(),
                evento.medicoNome(), evento.dataHora(), status, versao, agora);
    }
}

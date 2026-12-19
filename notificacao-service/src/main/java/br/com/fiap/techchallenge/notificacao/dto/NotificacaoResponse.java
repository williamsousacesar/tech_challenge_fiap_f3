package br.com.fiap.techchallenge.notificacao.dto;

import br.com.fiap.techchallenge.notificacao.model.Notificacao;
import br.com.fiap.techchallenge.notificacao.model.TipoNotificacao;

import java.time.Instant;
import java.time.LocalDateTime;

/** Notificação como o paciente a vê na API (sem o e-mail de destino nem o id do evento). */
public record NotificacaoResponse(
        Long id,
        TipoNotificacao tipo,
        Long consultaId,
        LocalDateTime dataHoraConsulta,
        String assunto,
        String mensagem,
        Instant enviadaEm
) {

    public static NotificacaoResponse de(Notificacao notificacao) {
        return new NotificacaoResponse(notificacao.getId(), notificacao.getTipo(), notificacao.getConsultaId(),
                notificacao.getDataHoraConsulta(), notificacao.getAssunto(), notificacao.getMensagem(),
                notificacao.getEnviadaEm());
    }
}

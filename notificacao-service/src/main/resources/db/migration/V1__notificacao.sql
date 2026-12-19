-- Notificações enviadas aos pacientes a partir dos eventos de consulta.
-- event_id é único: é o que garante a idempotência (o mesmo evento nunca gera duas notificações).
CREATE TABLE notificacao (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id            UUID         NOT NULL,
    tipo                VARCHAR(40)  NOT NULL,
    consulta_id         BIGINT       NOT NULL,
    paciente_id         BIGINT       NOT NULL,
    destinatario        VARCHAR(255) NOT NULL,
    assunto             VARCHAR(200) NOT NULL,
    mensagem            TEXT         NOT NULL,
    data_hora_consulta  TIMESTAMP    NOT NULL,
    enviada_em          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_notificacao_event_id UNIQUE (event_id)
);

CREATE INDEX idx_notificacao_paciente ON notificacao (paciente_id);
CREATE INDEX idx_notificacao_consulta ON notificacao (consulta_id);

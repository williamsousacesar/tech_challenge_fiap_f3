-- Controle do lembrete enviado 24 h antes de cada consulta (um por consulta).
-- PENDENTE: aguardando a janela de envio; ENVIADO: já saiu; CANCELADO: consulta cancelada, não envia.
-- versao_consulta guarda a versão do último evento aplicado, para descartar eventos que chegam fora de ordem.
CREATE TABLE lembrete (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    consulta_id         BIGINT       NOT NULL,
    paciente_id         BIGINT       NOT NULL,
    paciente_nome       VARCHAR(255) NOT NULL,
    destinatario        VARCHAR(255) NOT NULL,
    medico_nome         VARCHAR(255) NOT NULL,
    data_hora_consulta  TIMESTAMP    NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    versao_consulta     BIGINT       NOT NULL,
    enviado_em          TIMESTAMP WITH TIME ZONE,
    atualizado_em       TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_lembrete_consulta UNIQUE (consulta_id)
);

-- Consulta do job: lembretes pendentes cuja consulta cai nas próximas 24 h.
CREATE INDEX idx_lembrete_pendentes ON lembrete (status, data_hora_consulta);

-- Base de leitura do histórico: uma linha por consulta, mantida a partir dos eventos do agendamento.
-- consulta_id é a chave (o mesmo id do agendamento), o que permite o upsert por consulta.
-- versao guarda a versão do último evento aplicado: eventos com versão menor ou igual são descartados
-- (chegaram atrasados ou repetidos). prontuario_versao faz o mesmo controle só para o prontuário.
CREATE TABLE consulta_historico (
    consulta_id         BIGINT       PRIMARY KEY,
    paciente_id         BIGINT       NOT NULL,
    paciente_nome       VARCHAR(255) NOT NULL,
    medico_id           BIGINT       NOT NULL,
    medico_nome         VARCHAR(255) NOT NULL,
    data_hora           TIMESTAMP    NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    prontuario          TEXT,
    versao              BIGINT       NOT NULL,
    prontuario_versao   BIGINT,
    ultimo_evento_id    UUID         NOT NULL,
    atualizado_em       TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Consultas do histórico (Etapa 10): por paciente e por médico, ordenadas pela data.
CREATE INDEX idx_historico_paciente_data ON consulta_historico (paciente_id, data_hora);
CREATE INDEX idx_historico_medico_data   ON consulta_historico (medico_id, data_hora);

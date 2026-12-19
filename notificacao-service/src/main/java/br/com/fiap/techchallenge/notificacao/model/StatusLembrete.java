package br.com.fiap.techchallenge.notificacao.model;

public enum StatusLembrete {
    /** Aguardando entrar na janela de 24 h antes da consulta. */
    PENDENTE,
    /** Já enviado ao paciente. */
    ENVIADO,
    /** A consulta foi cancelada: o lembrete não deve sair. */
    CANCELADO
}

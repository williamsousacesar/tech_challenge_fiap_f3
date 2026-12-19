package br.com.fiap.techchallenge.agendamento.dto;

import br.com.fiap.techchallenge.agendamento.model.Consulta;
import br.com.fiap.techchallenge.agendamento.model.StatusConsulta;
import br.com.fiap.techchallenge.agendamento.model.Usuario;

import java.time.LocalDateTime;

/**
 * Consulta devolvida pela API. Traz só o id e o nome de paciente e médico (nunca senha ou outros dados).
 */
public record ConsultaResponse(
        Long id,
        Pessoa paciente,
        Pessoa medico,
        LocalDateTime dataHora,
        StatusConsulta status,
        String motivo,
        String prontuario,
        LocalDateTime criadoEm,
        LocalDateTime atualizadoEm
) {

    /** Resumo de uma pessoa envolvida na consulta. */
    public record Pessoa(Long id, String nome) {

        static Pessoa de(Usuario usuario) {
            return new Pessoa(usuario.getId(), usuario.getNome());
        }
    }

    public static ConsultaResponse de(Consulta consulta) {
        return new ConsultaResponse(
                consulta.getId(),
                Pessoa.de(consulta.getPaciente()),
                Pessoa.de(consulta.getMedico()),
                consulta.getDataHora(),
                consulta.getStatus(),
                consulta.getMotivo(),
                consulta.getProntuario(),
                consulta.getCriadoEm(),
                consulta.getAtualizadoEm());
    }
}

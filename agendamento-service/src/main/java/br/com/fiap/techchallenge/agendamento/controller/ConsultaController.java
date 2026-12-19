package br.com.fiap.techchallenge.agendamento.controller;

import br.com.fiap.techchallenge.agendamento.dto.ConsultaRequest;
import br.com.fiap.techchallenge.agendamento.dto.ConsultaResponse;
import br.com.fiap.techchallenge.agendamento.dto.ProntuarioRequest;
import br.com.fiap.techchallenge.agendamento.service.ConsultaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/consultas")
@Tag(name = "Consultas", description = "Agendamento e acompanhamento de consultas")
public class ConsultaController {

    private final ConsultaService consultaService;

    public ConsultaController(ConsultaService consultaService) {
        this.consultaService = consultaService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registra uma consulta")
    public ConsultaResponse criar(@Valid @RequestBody ConsultaRequest request) {
        return consultaService.criar(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Altera uma consulta agendada")
    public ConsultaResponse atualizar(@PathVariable Long id, @Valid @RequestBody ConsultaRequest request) {
        return consultaService.atualizar(id, request);
    }

    @PatchMapping("/{id}/cancelar")
    @Operation(summary = "Cancela uma consulta agendada")
    public ConsultaResponse cancelar(@PathVariable Long id) {
        return consultaService.cancelar(id);
    }

    @PatchMapping("/{id}/prontuario")
    @Operation(summary = "Registra o prontuário da consulta")
    public ConsultaResponse registrarProntuario(@PathVariable Long id,
                                                @Valid @RequestBody ProntuarioRequest request) {
        return consultaService.registrarProntuario(id, request);
    }

    @GetMapping
    @Operation(summary = "Lista consultas")
    public List<ConsultaResponse> listar() {
        return consultaService.listar();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalha uma consulta")
    public ConsultaResponse buscar(@PathVariable Long id) {
        return consultaService.buscar(id);
    }
}

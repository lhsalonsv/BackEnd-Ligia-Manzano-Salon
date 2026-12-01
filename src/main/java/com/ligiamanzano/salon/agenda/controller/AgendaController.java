package com.ligiamanzano.salon.agenda.controller;

import com.ligiamanzano.salon.agenda.dto.AgendaDTO;
import com.ligiamanzano.salon.agenda.service.CitaService;
import com.ligiamanzano.salon.security.Permisos;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/agenda")
@PreAuthorize(Permisos.AGENDA_LECTURA)
@RequiredArgsConstructor
public class AgendaController {

    private final CitaService service;

    @GetMapping
    public AgendaDTO delDia(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return service.agendaDelDia(fecha);
    }
}

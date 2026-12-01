package com.ligiamanzano.salon.agenda.controller;

import com.ligiamanzano.salon.agenda.dto.CitaDTO;
import com.ligiamanzano.salon.agenda.service.CitaService;
import com.ligiamanzano.salon.security.Permisos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/citas")
@PreAuthorize(Permisos.AGENDA_LECTURA)
@RequiredArgsConstructor
public class CitaController {

    private final CitaService service;

    @GetMapping("/{id}")
    public CitaDTO obtener(@PathVariable int id) {
        return service.obtener(id);
    }
}

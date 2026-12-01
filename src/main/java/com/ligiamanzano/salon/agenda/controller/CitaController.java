package com.ligiamanzano.salon.agenda.controller;

import com.ligiamanzano.salon.agenda.dto.CitaDTO;
import com.ligiamanzano.salon.agenda.dto.CitaRequest;
import com.ligiamanzano.salon.agenda.dto.EstadoCitaRequest;
import com.ligiamanzano.salon.agenda.service.CitaService;
import com.ligiamanzano.salon.security.Permisos;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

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

    @PostMapping
    @PreAuthorize(Permisos.CAJA)
    public ResponseEntity<CitaDTO> crear(@RequestBody CitaRequest dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize(Permisos.CAJA)
    public CitaDTO reprogramar(@PathVariable int id, @RequestBody CitaRequest dto) {
        return service.reprogramar(id, dto);
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize(Permisos.CAJA)
    public CitaDTO cambiarEstado(@PathVariable int id, @RequestBody EstadoCitaRequest dto) {
        return service.cambiarEstado(id, dto);
    }
}

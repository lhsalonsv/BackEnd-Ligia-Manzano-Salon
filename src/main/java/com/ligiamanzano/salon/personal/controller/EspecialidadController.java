package com.ligiamanzano.salon.personal.controller;

import com.ligiamanzano.salon.personal.dto.EspecialidadDTO;
import com.ligiamanzano.salon.personal.dto.EspecialidadRequest;
import com.ligiamanzano.salon.personal.service.EspecialidadService;
import com.ligiamanzano.salon.security.Permisos;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/especialidades")
@RequiredArgsConstructor
public class EspecialidadController {

    private final EspecialidadService service;

    @GetMapping
    public List<EspecialidadDTO> listar() {
        return service.listarConEmpleados();
    }

    @PostMapping
    @PreAuthorize(Permisos.ADMIN)
    public ResponseEntity<EspecialidadDTO> crear(@Valid @RequestBody EspecialidadRequest dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(dto));
    }
}
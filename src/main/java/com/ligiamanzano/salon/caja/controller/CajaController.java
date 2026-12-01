package com.ligiamanzano.salon.caja.controller;

import com.ligiamanzano.salon.caja.dto.*;
import com.ligiamanzano.salon.caja.service.CajaService;
import com.ligiamanzano.salon.security.Permisos;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cajas")
@PreAuthorize(Permisos.CAJA)
@RequiredArgsConstructor
public class CajaController {

    private final CajaService service;

    @GetMapping("/actual")
    public CajaActualDTO actual() {
        return service.actual();
    }

    @PostMapping
    public ResponseEntity<CajaDTO> abrir(@Valid @RequestBody AperturaCajaRequest dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.abrir(dto));
    }

    @PostMapping("/{id}/cerrar")
    public CierreCajaDTO cerrar(@PathVariable int id, @Valid @RequestBody CierreCajaRequest dto) {
        return service.cerrar(id, dto);
    }
}

package com.ligiamanzano.salon.ventas.controller;

import com.ligiamanzano.salon.security.Permisos;
import com.ligiamanzano.salon.ventas.dto.VentaDTO;
import com.ligiamanzano.salon.ventas.dto.VentaRequest;
import com.ligiamanzano.salon.ventas.service.VentaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ventas")
@PreAuthorize(Permisos.CAJA)
@RequiredArgsConstructor
public class VentaController {

    private final VentaService service;

    @PostMapping
    public ResponseEntity<VentaDTO> cobrar(@RequestBody VentaRequest dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.cobrar(dto));
    }
}

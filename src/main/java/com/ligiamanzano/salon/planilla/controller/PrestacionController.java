package com.ligiamanzano.salon.planilla.controller;

import com.ligiamanzano.salon.planilla.dto.PagoPrestacionRequest;
import com.ligiamanzano.salon.planilla.dto.PrestacionesDTO;
import com.ligiamanzano.salon.planilla.service.PrestacionService;
import com.ligiamanzano.salon.security.Permisos;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/prestaciones")
@RequiredArgsConstructor
@PreAuthorize(Permisos.PERSONAL_LECTURA)
public class PrestacionController {

    private final PrestacionService service;

    @GetMapping
    public PrestacionesDTO consultar(@RequestParam(required = false) String tipo, @RequestParam(required = false) Integer anio) {
        return service.consultar(tipo, anio);
    }

    @PostMapping
    public PrestacionesDTO pagar(@Valid @RequestBody PagoPrestacionRequest request) {
        return service.pagar(request);
    }
}

package com.ligiamanzano.salon.facturacion.controller;

import com.ligiamanzano.salon.facturacion.dto.EstadoHaciendaDTO;
import com.ligiamanzano.salon.facturacion.service.ContingenciaService;
import com.ligiamanzano.salon.security.Permisos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/contingencia")
@PreAuthorize(Permisos.FACTURACION)
@RequiredArgsConstructor
public class ContingenciaController {

    private final ContingenciaService service;

    @PostMapping("/reintentar")
    public EstadoHaciendaDTO reintentar() {
        return service.reintentar();
    }
}

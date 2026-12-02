package com.ligiamanzano.salon.facturacion.controller;

import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.ligiamanzano.salon.facturacion.dto.DtesDTO;
import com.ligiamanzano.salon.facturacion.service.DteConsultaService;
import com.ligiamanzano.salon.security.Permisos;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/dtes")
@PreAuthorize(Permisos.TODOS)
@RequiredArgsConstructor
public class DteController {

    private final DteConsultaService service;

    @GetMapping
    public DtesDTO listar(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                          @RequestParam(required = false) String buscar) {
        return service.listar(fecha, buscar);
    }

    @GetMapping("/{id}")
    public DteDetalleDTO obtener(@PathVariable int id) {
        return service.obtener(id);
    }
}

package com.ligiamanzano.salon.reportes.controller;

import com.ligiamanzano.salon.reportes.dto.ReporteVentasDTO;
import com.ligiamanzano.salon.reportes.service.ReporteService;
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
@RequestMapping("/api/reportes")
@PreAuthorize(Permisos.REPORTES)
@RequiredArgsConstructor
public class ReporteController {

    private final ReporteService service;

    @GetMapping("/ventas")
    public ReporteVentasDTO ventas(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return service.ventas(desde, hasta);
    }
}

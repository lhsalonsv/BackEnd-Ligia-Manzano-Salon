package com.ligiamanzano.salon.planilla.controller;

import com.ligiamanzano.salon.planilla.dto.AjustePlanillaRequest;
import com.ligiamanzano.salon.planilla.dto.CerrarPlanillaRequest;
import com.ligiamanzano.salon.planilla.dto.ComisionMovimientoDTO;
import com.ligiamanzano.salon.planilla.dto.QuincenaPlanillaDTO;
import com.ligiamanzano.salon.planilla.dto.ReabrirPlanillaRequest;
import com.ligiamanzano.salon.planilla.service.PlanillaService;
import com.ligiamanzano.salon.security.Permisos;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/planillas")
@RequiredArgsConstructor
@PreAuthorize(Permisos.PERSONAL_LECTURA)
public class PlanillaController {

    private final PlanillaService service;

    @GetMapping("/quincena")
    public QuincenaPlanillaDTO quincena(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio) {
        return service.quincena(inicio);
    }

    @GetMapping("/quincena/{inicio}/empleados/{idEmpleado}/comisiones")
    public List<ComisionMovimientoDTO> comisiones(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                                                  @PathVariable Integer idEmpleado) {
        return service.comisiones(inicio, idEmpleado);
    }

    @PutMapping("/quincena/{inicio}/empleados/{idEmpleado}")
    public QuincenaPlanillaDTO ajustar(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                                       @PathVariable Integer idEmpleado, @RequestBody AjustePlanillaRequest request) {
        return service.ajustar(inicio, idEmpleado, request);
    }

    @PostMapping("/quincena/{inicio}/cerrar")
    public QuincenaPlanillaDTO cerrar(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                                      @Valid @RequestBody CerrarPlanillaRequest request) {
        return service.cerrar(inicio, request.totalLiquido());
    }

    @PostMapping("/quincena/{inicio}/reabrir")
    public QuincenaPlanillaDTO reabrir(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                                       @Valid @RequestBody ReabrirPlanillaRequest request) {
        return service.reabrir(inicio, request.motivo());
    }
}

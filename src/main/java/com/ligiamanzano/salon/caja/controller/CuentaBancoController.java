package com.ligiamanzano.salon.caja.controller;

import com.ligiamanzano.salon.caja.dto.CuentaBancoDTO;
import com.ligiamanzano.salon.caja.service.CuentaBancoService;
import com.ligiamanzano.salon.security.Permisos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/cuentas-banco")
@PreAuthorize(Permisos.TODOS)
@RequiredArgsConstructor
public class CuentaBancoController {

    private final CuentaBancoService service;

    @GetMapping
    public List<CuentaBancoDTO> listar() {
        return service.listar();
    }
}

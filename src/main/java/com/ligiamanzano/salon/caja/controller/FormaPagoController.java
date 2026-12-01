package com.ligiamanzano.salon.caja.controller;

import com.ligiamanzano.salon.caja.dto.FormaPagoActivaDTO;
import com.ligiamanzano.salon.caja.service.CajaService;
import com.ligiamanzano.salon.security.Permisos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/formas-pago")
@PreAuthorize(Permisos.CAJA)
@RequiredArgsConstructor
public class FormaPagoController {

    private final CajaService service;

    @GetMapping
    public List<FormaPagoActivaDTO> listar() {
        return service.formasPago();
    }
}

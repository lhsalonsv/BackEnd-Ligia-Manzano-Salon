package com.ligiamanzano.salon.promociones.controller;

import com.ligiamanzano.salon.common.request.ActivoRequest;
import com.ligiamanzano.salon.promociones.dto.PromocionDTO;
import com.ligiamanzano.salon.promociones.dto.PromocionFechaRequest;
import com.ligiamanzano.salon.promociones.dto.PromocionRequest;
import com.ligiamanzano.salon.promociones.service.PromocionService;
import com.ligiamanzano.salon.security.Permisos;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/promociones")
@PreAuthorize(Permisos.CAJA)
@RequiredArgsConstructor
public class PromocionController {

    private final PromocionService service;

    @GetMapping
    public List<PromocionDTO> listar() {
        return service.listar();
    }

    @PostMapping
    public ResponseEntity<PromocionDTO> crear(@RequestBody PromocionRequest dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(dto));
    }

    @PutMapping("/{id}")
    public PromocionDTO actualizar(@PathVariable int id, @RequestBody PromocionRequest dto) {
        return service.actualizar(id, dto);
    }

    @PatchMapping("/{id}/activo")
    public PromocionDTO cambiarActivo(@PathVariable int id, @Valid @RequestBody ActivoRequest dto) {
        return service.cambiarActivo(id, dto.activo());
    }

    @PostMapping("/{id}/fechas")
    public ResponseEntity<PromocionDTO> agregarFechas(@PathVariable int id, @RequestBody PromocionFechaRequest dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.agregarFechas(id, dto));
    }

    @PutMapping("/{id}/fechas/{idFecha}")
    public PromocionDTO cambiarFechas(@PathVariable int id, @PathVariable int idFecha, @RequestBody PromocionFechaRequest dto) {
        return service.cambiarFechas(id, idFecha, dto);
    }

    @DeleteMapping("/{id}/fechas/{idFecha}")
    public PromocionDTO quitarFechas(@PathVariable int id, @PathVariable int idFecha) {
        return service.quitarFechas(id, idFecha);
    }
}

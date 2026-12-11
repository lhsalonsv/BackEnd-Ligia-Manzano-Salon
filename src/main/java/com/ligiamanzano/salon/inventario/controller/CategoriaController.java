package com.ligiamanzano.salon.inventario.controller;

import com.ligiamanzano.salon.inventario.dto.CategoriaDTO;
import com.ligiamanzano.salon.inventario.dto.CategoriaRequest;
import com.ligiamanzano.salon.inventario.service.CategoriaService;
import com.ligiamanzano.salon.security.Permisos;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categorias")
@RequiredArgsConstructor
public class CategoriaController {

    private final CategoriaService service;

    @GetMapping
    public List<CategoriaDTO> listar() {
        return service.listar();
    }

    @PostMapping
    @PreAuthorize(Permisos.CATALOGOS)
    public ResponseEntity<CategoriaDTO> crear(@Valid @RequestBody CategoriaRequest dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize(Permisos.CATALOGOS)
    public CategoriaDTO renombrar(@PathVariable int id, @Valid @RequestBody CategoriaRequest dto) {
        return service.renombrar(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(Permisos.CATALOGOS)
    public ResponseEntity<Void> borrar(@PathVariable int id) {
        service.borrar(id);
        return ResponseEntity.noContent().build();
    }
}

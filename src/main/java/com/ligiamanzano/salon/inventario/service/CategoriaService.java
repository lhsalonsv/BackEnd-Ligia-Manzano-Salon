package com.ligiamanzano.salon.inventario.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.inventario.dto.CategoriaDTO;
import com.ligiamanzano.salon.inventario.dto.CategoriaRequest;
import com.ligiamanzano.salon.inventario.entity.CategoriaEntity;
import com.ligiamanzano.salon.inventario.repository.CategoriaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CategoriaService {

    private final CategoriaRepository repo;
    private final BitacoraService bitacora;

    public List<CategoriaDTO> listar() {
        return repo.findAllByOrderByNombreCategoriaAsc().stream()
                .map(CategoriaService::convertirADTO)
                .toList();
    }

    @Transactional
    public CategoriaDTO crear(CategoriaRequest dto) {
        String nombre = Texto.limpio(dto.nombreCategoria());
        repo.buscarMismoNombre(nombre).ifPresent(otra -> {
            throw new ConflictoException("La categoría " + otra.getNombreCategoria() + " ya existe.", "CATEGORIA_DUPLICADA",
                    Map.of("nombreCategoria", "Ya existe esta categoría."),
                    Map.of("idCategoriaExistente", otra.getIdCategoria()));
        });
        CategoriaEntity c = new CategoriaEntity();
        c.setNombreCategoria(nombre);
        repo.save(c);
        bitacora.registrarCambios(BitacoraService.INVENTARIO, "CREAR", "CATEGORIA", c.getIdCategoria(),
                "Agregó la categoría " + nombre, null, Map.of("nombreCategoria", nombre));
        return convertirADTO(c);
    }

    private static CategoriaDTO convertirADTO(CategoriaEntity c) {
        return new CategoriaDTO(c.getIdCategoria(), c.getNombreCategoria());
    }

    public boolean existe(Integer idCategoria) {
        return idCategoria != null && repo.existsById(idCategoria);
    }
}
package com.ligiamanzano.salon.inventario.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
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

    private static final String ENTIDAD = "CATEGORIA";

    private final CategoriaRepository repo;
    private final BitacoraService bitacora;

    public List<CategoriaDTO> listar() {
        return repo.findAllByOrderByNombreCategoriaAsc().stream()
                .map(CategoriaService::convertirADTO)
                .toList();
    }

    public boolean existe(Integer idCategoria) {
        return idCategoria != null && repo.existsById(idCategoria);
    }

    @Transactional
    public CategoriaDTO crear(CategoriaRequest dto) {
        String nombre = Texto.limpio(dto.nombreCategoria());
        revisarQueNoExista(nombre, null);
        CategoriaEntity c = new CategoriaEntity();
        c.setNombreCategoria(nombre);
        repo.save(c);
        bitacora.registrarCambios(BitacoraService.INVENTARIO, "CREAR", ENTIDAD, c.getIdCategoria(),
                "Agregó la categoría " + nombre, null, Map.of("nombreCategoria", nombre));
        return convertirADTO(c);
    }

    @Transactional
    public CategoriaDTO renombrar(int idCategoria, CategoriaRequest dto) {
        CategoriaEntity c = buscar(idCategoria);
        String nombre = Texto.limpio(dto.nombreCategoria());
        revisarQueNoExista(nombre, idCategoria);
        String antes = c.getNombreCategoria();
        c.setNombreCategoria(nombre);
        bitacora.registrarCambios(BitacoraService.INVENTARIO, "EDITAR", ENTIDAD, idCategoria,
                "Cambió la categoría " + antes + " a " + nombre,
                Map.of("nombreCategoria", antes), Map.of("nombreCategoria", nombre));
        return convertirADTO(c);
    }

    @Transactional
    public void borrar(int idCategoria) {
        CategoriaEntity c = buscar(idCategoria);
        long productos = repo.productosQueLaUsan(idCategoria);
        if (productos > 0) {
            throw new ConflictoException(UsoDeCatalogo.productos(productos) + ": cámbieles la categoría antes de borrarla.",
                    "CATEGORIA_EN_USO", null);
        }
        repo.delete(c);
        repo.flush();
        bitacora.registrarCambios(BitacoraService.INVENTARIO, "BORRAR", ENTIDAD, idCategoria,
                "Borró la categoría " + c.getNombreCategoria(), Map.of("nombreCategoria", c.getNombreCategoria()), null);
    }

    private CategoriaEntity buscar(int idCategoria) {
        return repo.findById(idCategoria)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la categoría."));
    }

    private void revisarQueNoExista(String nombre, Integer idActual) {
        repo.buscarMismoNombre(nombre, idActual).ifPresent(otra -> {
            throw new ConflictoException("La categoría " + otra.getNombreCategoria() + " ya existe.", "CATEGORIA_DUPLICADA",
                    Map.of("nombreCategoria", "Ya existe esta categoría."),
                    Map.of("idCategoriaExistente", otra.getIdCategoria()));
        });
    }

    private static CategoriaDTO convertirADTO(CategoriaEntity c) {
        return new CategoriaDTO(c.getIdCategoria(), c.getNombreCategoria());
    }
}

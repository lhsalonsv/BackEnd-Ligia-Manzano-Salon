package com.ligiamanzano.salon.inventario.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.inventario.dto.MarcaDTO;
import com.ligiamanzano.salon.inventario.dto.MarcaRequest;
import com.ligiamanzano.salon.inventario.entity.MarcaEntity;
import com.ligiamanzano.salon.inventario.repository.MarcaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MarcaService {

    private static final String ENTIDAD = "MARCA";

    private final MarcaRepository repo;
    private final BitacoraService bitacora;

    public List<MarcaDTO> listar() {
        return repo.findAllByOrderByNombreMarcaAsc().stream()
                .map(MarcaService::convertirADTO)
                .toList();
    }

    //Para que Productos valide pasando por el servicio dueño.
    public boolean existe(Integer idMarca) {
        return idMarca != null && repo.existsById(idMarca);
    }

    @Transactional
    public MarcaDTO crear(MarcaRequest dto) {
        String nombre = Texto.limpio(dto.nombreMarca());
        revisarQueNoExista(nombre, null);
        MarcaEntity m = new MarcaEntity();
        m.setNombreMarca(nombre);
        repo.save(m);
        bitacora.registrarCambios(BitacoraService.INVENTARIO, "CREAR", ENTIDAD, m.getIdMarca(),
                "Agregó la marca " + nombre, null, Map.of("nombreMarca", nombre));
        return convertirADTO(m);
    }

    @Transactional
    public MarcaDTO renombrar(int idMarca, MarcaRequest dto) {
        MarcaEntity m = buscar(idMarca);
        String nombre = Texto.limpio(dto.nombreMarca());
        revisarQueNoExista(nombre, idMarca);
        String antes = m.getNombreMarca();
        m.setNombreMarca(nombre);
        bitacora.registrarCambios(BitacoraService.INVENTARIO, "EDITAR", ENTIDAD, idMarca,
                "Cambió la marca " + antes + " a " + nombre,
                Map.of("nombreMarca", antes), Map.of("nombreMarca", nombre));
        return convertirADTO(m);
    }

    @Transactional
    public void borrar(int idMarca) {
        MarcaEntity m = buscar(idMarca);
        long productos = repo.productosQueLaUsan(idMarca);
        if (productos > 0) {
            throw new ConflictoException(UsoDeCatalogo.productos(productos) + ": cámbiales la marca antes de borrarla.",
                    "MARCA_EN_USO", null);
        }
        repo.delete(m);
        repo.flush();
        bitacora.registrarCambios(BitacoraService.INVENTARIO, "BORRAR", ENTIDAD, idMarca,
                "Borró la marca " + m.getNombreMarca(), Map.of("nombreMarca", m.getNombreMarca()), null);
    }

    private MarcaEntity buscar(int idMarca) {
        return repo.findById(idMarca)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la marca."));
    }

    private void revisarQueNoExista(String nombre, Integer idActual) {
        repo.buscarMismoNombre(nombre, idActual).ifPresent(otra -> {
            throw new ConflictoException("La marca " + otra.getNombreMarca() + " ya existe.", "MARCA_DUPLICADA",
                    Map.of("nombreMarca", "Ya existe esta marca."),
                    Map.of("idMarcaExistente", otra.getIdMarca()));
        });
    }

    private static MarcaDTO convertirADTO(MarcaEntity m) {
        return new MarcaDTO(m.getIdMarca(), m.getNombreMarca());
    }
}

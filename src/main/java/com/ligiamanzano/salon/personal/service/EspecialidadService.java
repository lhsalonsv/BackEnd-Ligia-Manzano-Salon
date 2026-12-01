package com.ligiamanzano.salon.personal.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.personal.dto.EspecialidadDTO;
import com.ligiamanzano.salon.personal.dto.EspecialidadRequest;
import com.ligiamanzano.salon.personal.entity.EspecialidadEntity;
import com.ligiamanzano.salon.personal.repository.EmpleadoConsultaRepository;
import com.ligiamanzano.salon.personal.repository.EspecialidadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EspecialidadService {

    private final EmpleadoConsultaRepository consultas;
    private final EspecialidadRepository repo;
    private final BitacoraService bitacora;

    public List<EspecialidadDTO> listarConEmpleados() {
        return consultas.especialidadesConEmpleados();
    }

    @Transactional
    public EspecialidadDTO crear(EspecialidadRequest dto) {
        String nombre = Texto.limpio(dto.nombreEspecialidad());
        repo.buscarMismoNombre(nombre).ifPresent(otra -> {
            throw new ConflictoException("La especialidad " + otra.getNombreEspecialidad() + " ya existe.", "ESPECIALIDAD_DUPLICADA",
                    Map.of("nombreEspecialidad", "Ya existe esta especialidad."),
                    Map.of("idEspecialidadExistente", otra.getIdEspecialidad()));
        });
        EspecialidadEntity e = new EspecialidadEntity();
        e.setNombreEspecialidad(nombre);
        repo.save(e);
        bitacora.registrarCambios(BitacoraService.SERVICIOS, "CREAR", "ESPECIALIDAD", e.getIdEspecialidad(),
                "Agregó la especialidad " + nombre, null, Map.of("nombreEspecialidad", nombre));
        return convertirADTO(e);
    }

    private static EspecialidadDTO convertirADTO(EspecialidadEntity e) {
        return new EspecialidadDTO(e.getIdEspecialidad(), e.getNombreEspecialidad(), List.of());
    }

    public boolean existe(Integer idEspecialidad) {
        return idEspecialidad != null && repo.existsById(idEspecialidad);
    }
}

package com.ligiamanzano.salon.personal.service;

import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.personal.dto.EspecialidadDTO;
import com.ligiamanzano.salon.personal.dto.EspecialidadRequest;
import com.ligiamanzano.salon.personal.entity.EspecialidadEntity;
import com.ligiamanzano.salon.personal.repository.EmpleadoConsultaRepository;
import com.ligiamanzano.salon.personal.repository.EspecialidadRepository;
import com.ligiamanzano.salon.personal.repository.EspecialidadRepository.Uso;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EspecialidadService {

    private static final String ENTIDAD = "ESPECIALIDAD";

    private final EmpleadoConsultaRepository consultas;
    private final EspecialidadRepository repo;
    private final BitacoraService bitacora;

    public List<EspecialidadDTO> listarConEmpleados() {
        return consultas.especialidadesConEmpleados();
    }

    public boolean existe(Integer idEspecialidad) {
        return idEspecialidad != null && repo.existsById(idEspecialidad);
    }

    public String letra(Integer idEspecialidad) {
        return idEspecialidad == null ? null : repo.findById(idEspecialidad).map(EspecialidadEntity::getLetra).orElse(null);
    }

    @Transactional
    public EspecialidadDTO crear(EspecialidadRequest dto) {
        String nombre = Texto.limpio(dto.nombreEspecialidad());
        revisarQueNoExista(nombre, null);
        EspecialidadEntity e = new EspecialidadEntity();
        e.setNombreEspecialidad(nombre);
        e.setLetra(Texto.mayusculas(dto.letra()));
        repo.save(e);
        bitacora.registrarCambios(BitacoraService.SERVICIOS, "CREAR", ENTIDAD, e.getIdEspecialidad(),
                "Agregó la especialidad " + nombre, null, datosBitacora(e));
        return new EspecialidadDTO(e.getIdEspecialidad(), e.getNombreEspecialidad(), e.getLetra(), List.of());
    }

    @Transactional
    public EspecialidadDTO renombrar(int idEspecialidad, EspecialidadRequest dto) {
        EspecialidadEntity e = buscar(idEspecialidad);
        String nombre = Texto.limpio(dto.nombreEspecialidad());
        revisarQueNoExista(nombre, idEspecialidad);
        String antes = e.getNombreEspecialidad();
        Map<String, Object> datosAntes = datosBitacora(e);
        e.setNombreEspecialidad(nombre);
        e.setLetra(Texto.mayusculas(dto.letra()));
        repo.flush();
        bitacora.registrarCambios(BitacoraService.SERVICIOS, "EDITAR", ENTIDAD, idEspecialidad,
                antes.equals(nombre) ? "Editó la especialidad " + nombre : "Cambió la especialidad " + antes + " a " + nombre,
                datosAntes, datosBitacora(e));
        return consultas.especialidadesConEmpleados().stream()
                .filter(x -> x.idEspecialidad() == idEspecialidad)
                .findFirst()
                .orElseThrow();
    }

    @Transactional
    public void borrar(int idEspecialidad) {
        EspecialidadEntity e = buscar(idEspecialidad);
        List<String> usos = new ArrayList<>();
        long quienes = 0;
        Uso servicios = repo.serviciosQueLaUsan(idEspecialidad);
        if (servicios.getTotal() > 0) {
            usos.add(cuenta(servicios, "servicio", "servicios", " inactivo", " inactivos", " (con los inactivos)"));
            quienes += servicios.getTotal();
        }
        Uso empleados = repo.empleadosQueLaUsan(idEspecialidad);
        if (empleados.getTotal() > 0) {
            usos.add(cuenta(empleados, "empleada", "empleadas", " de baja", " de baja", " (con las de baja)"));
            quienes += empleados.getTotal();
        }
        if (!usos.isEmpty()) {
            throw new ConflictoException((quienes == 1 ? "La usa " : "La usan ") + Texto.enumerar(usos)
                    + ": cámbiales la especialidad antes de borrarla.", "ESPECIALIDAD_EN_USO", null);
        }
        repo.delete(e);
        repo.flush();
        bitacora.registrarCambios(BitacoraService.SERVICIOS, "BORRAR", ENTIDAD, idEspecialidad,
                "Borró la especialidad " + e.getNombreEspecialidad(), datosBitacora(e), null);
    }

    private static Map<String, Object> datosBitacora(EspecialidadEntity e) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("nombreEspecialidad", e.getNombreEspecialidad());
        datos.put("letra", e.getLetra());
        return datos;
    }

    private EspecialidadEntity buscar(int idEspecialidad) {
        return repo.findById(idEspecialidad)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la especialidad."));
    }

    private void revisarQueNoExista(String nombre, Integer idActual) {
        repo.buscarMismoNombre(nombre, idActual).ifPresent(otra -> {
            throw new ConflictoException("La especialidad " + otra.getNombreEspecialidad() + " ya existe.", "ESPECIALIDAD_DUPLICADA",
                    Map.of("nombreEspecialidad", "Ya existe esta especialidad."),
                    Map.of("idEspecialidadExistente", otra.getIdEspecialidad()));
        });
    }

    private static String cuenta(Uso uso, String uno, String varios, String todosUno, String todosVarios, String algunos) {
        long total = uso.getTotal();
        long inactivos = uso.getInactivos();
        String texto = total == 1 ? "1 " + uno : total + " " + varios;
        if (inactivos == 0) return texto;
        if (inactivos == total) return texto + (total == 1 ? todosUno : todosVarios);
        return texto + algunos;
    }
}

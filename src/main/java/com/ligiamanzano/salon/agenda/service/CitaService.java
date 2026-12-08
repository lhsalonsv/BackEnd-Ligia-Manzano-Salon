package com.ligiamanzano.salon.agenda.service;

import com.ligiamanzano.salon.agenda.dto.AgendaDTO;
import com.ligiamanzano.salon.agenda.dto.CitaDTO;
import com.ligiamanzano.salon.agenda.dto.CitaRequest;
import com.ligiamanzano.salon.agenda.dto.EstadoCitaRequest;
import com.ligiamanzano.salon.agenda.dto.HorarioDiaDTO;
import com.ligiamanzano.salon.agenda.dto.ServicioCitaDTO;
import com.ligiamanzano.salon.agenda.entity.CitaEntity;
import com.ligiamanzano.salon.agenda.entity.CitaServicioEntity;
import com.ligiamanzano.salon.agenda.repository.CitaConsultaRepository;
import com.ligiamanzano.salon.agenda.repository.CitaRepository;
import com.ligiamanzano.salon.agenda.repository.CitaServicioRepository;
import com.ligiamanzano.salon.agenda.service.DisponibilidadService.Tramo;
import com.ligiamanzano.salon.bitacora.service.BitacoraService;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.configuracion.service.ConfiguracionService;
import com.ligiamanzano.salon.security.UsuarioActual;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CitaService {

    private static final String ENTIDAD = "CITA";
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("H:mm");
    private static final Map<String, Set<String>> TRANSICIONES = Map.of(
            CitaEntity.AGENDADA, Set.of(CitaEntity.EN_CURSO, CitaEntity.NO_VINO, CitaEntity.CANCELADA),
            CitaEntity.EN_CURSO, Set.of(CitaEntity.CANCELADA));
    private static final Set<String> ESTADOS_PEDIBLES = Set.of(CitaEntity.EN_CURSO, CitaEntity.NO_VINO, CitaEntity.CANCELADA);
    private static final Map<String, String> NOMBRES_ESTADO = Map.of(
            "AGENDADA", "agendada", "EN_CURSO", "en curso", "ATENDIDA", "atendida",
            "CANCELADA", "cancelada", "NO_VINO", "no se presentó");

    private final CitaConsultaRepository consultas;
    private final CitaRepository repo;
    private final CitaServicioRepository servicioRepo;
    private final DisponibilidadService disponibilidad;
    private final ConfiguracionService configuracion;
    private final BitacoraService bitacora;

    public AgendaDTO agendaDelDia(LocalDate fecha) {
        short dia = (short) fecha.getDayOfWeek().getValue();
        HorarioDiaDTO horario = configuracion.listarHorarioSalon().stream()
                .filter(h -> h.diaSemana() == dia && h.abierto())
                .findFirst()
                .map(h -> new HorarioDiaDTO(true, h.horaAbre(), h.horaCierra()))
                .orElse(new HorarioDiaDTO(false, null, null));
        return new AgendaDTO(fecha, horario, consultas.estilistas(dia), consultas.delDia(fecha));
    }

    public CitaDTO obtener(int idCita) {
        return consultas.una(idCita)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la cita."));
    }

    @Transactional
    public CitaDTO crear(CitaRequest dto) {
        List<Tramo> tramos = disponibilidad.revisar(dto, null);
        CitaEntity c = new CitaEntity();
        c.setIdCliente(dto.idCliente());
        c.setNotas(Texto.limpio(dto.notas()));
        c.setEstado(CitaEntity.AGENDADA);
        c.setIdUsuarioCrea(UsuarioActual.id());
        repo.saveAndFlush(c);
        guardarServicios(c.getIdCita(), tramos);
        CitaDTO cita = obtener(c.getIdCita());
        bitacora.registrarCambios(BitacoraService.AGENDA, "CREAR", ENTIDAD, c.getIdCita(),
                "Agendó a " + nombre(cita) + " el " + cuando(cita) + " (" + servicios(cita) + ")", null, datosBitacora(cita));
        return cita;
    }

    @Transactional
    public CitaDTO reprogramar(int idCita, CitaRequest dto) {
        CitaEntity c = repo.findById(idCita)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la cita."));
        if (!CitaEntity.AGENDADA.equals(c.getEstado())) {
            throw new ConflictoException("Solo se reprograma una cita agendada; esta está " + c.getEstado() + ".",
                    "ESTADO_INVALIDO", null);
        }
        List<Tramo> tramos = disponibilidad.revisar(dto, idCita);
        CitaDTO antes = obtener(idCita);
        servicioRepo.deleteAll(servicioRepo.findAllByIdCita(idCita));
        servicioRepo.flush();
        c.setIdCliente(dto.idCliente());
        c.setNotas(Texto.limpio(dto.notas()));
        repo.saveAndFlush(c);
        guardarServicios(idCita, tramos);
        CitaDTO despues = obtener(idCita);
        bitacora.registrarCambios(BitacoraService.AGENDA, "MOVER", ENTIDAD, idCita,
                "Reprogramó la cita de " + nombre(despues) + " al " + cuando(despues), datosBitacora(antes), datosBitacora(despues));
        return despues;
    }

    @Transactional
    public CitaDTO cambiarEstado(int idCita, EstadoCitaRequest dto) {
        String nuevo = dto.estado() == null ? null : dto.estado().trim().toUpperCase(Locale.ROOT);
        if (nuevo == null || !ESTADOS_PEDIBLES.contains(nuevo)) {
            throw new OperacionInvalidaException("Revisa los campos marcados", "DATOS_INVALIDOS",
                    Map.of("estado", "Elige EN_CURSO, NO_VINO o CANCELADA."));
        }
        CitaEntity c = repo.findById(idCita)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la cita."));
        String antes = c.getEstado();
        if (!TRANSICIONES.getOrDefault(antes, Set.of()).contains(nuevo)) {
            throw new ConflictoException("La cita está " + NOMBRES_ESTADO.get(antes) + ": no se puede cambiar a "
                    + NOMBRES_ESTADO.get(nuevo) + ".", "ESTADO_INVALIDO", null);
        }
        revisarDia(nuevo, obtener(idCita).inicio().toLocalDate());
        c.setEstado(nuevo);
        repo.saveAndFlush(c);
        CitaDTO cita = obtener(idCita);
        String descripcion = switch (nuevo) {
            case CitaEntity.EN_CURSO -> "Marcó que llegó " + nombre(cita) + " (cita del " + cuando(cita) + ")";
            case CitaEntity.NO_VINO -> "Marcó que no se presentó " + nombre(cita) + " (cita del " + cuando(cita) + ")";
            default -> "Canceló la cita de " + nombre(cita) + " del " + cuando(cita);
        };
        bitacora.registrarCambios(BitacoraService.AGENDA, CitaEntity.CANCELADA.equals(nuevo) ? "CANCELAR" : "EDITAR",
                ENTIDAD, idCita, descripcion, Map.of("estado", antes), Map.of("estado", nuevo));
        return cita;
    }

    private static void revisarDia(String nuevo, LocalDate dia) {
        LocalDate hoy = Fechas.hoy();
        if (CitaEntity.EN_CURSO.equals(nuevo) && !dia.equals(hoy)) {
            throw new ConflictoException("Solo se marca que llegó el mismo día de la cita (" + dia.format(DIA) + ").",
                    "ESTADO_INVALIDO", null);
        }
        if (CitaEntity.NO_VINO.equals(nuevo) && dia.isAfter(hoy)) {
            throw new ConflictoException("La cita es el " + dia.format(DIA) + ": todavía no se puede marcar que no vino.",
                    "ESTADO_INVALIDO", null);
        }
    }

    public void revisarParaCobro(int idCita) {
        CitaEntity c = repo.findById(idCita)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la cita."));
        if (consultas.tieneVenta(idCita)) {
            throw new ConflictoException("Esa cita ya se cobró.", "CITA_COBRADA", null);
        }
        if (!CitaEntity.AGENDADA.equals(c.getEstado()) && !CitaEntity.EN_CURSO.equals(c.getEstado())) {
            throw new ConflictoException("La cita está " + NOMBRES_ESTADO.get(c.getEstado()) + ": no se puede cobrar.",
                    "ESTADO_INVALIDO", null);
        }
    }

    @Transactional
    public void marcarAtendida(int idCita) {
        CitaEntity c = repo.findById(idCita).orElseThrow();
        c.setEstado(CitaEntity.ATENDIDA);
        repo.saveAndFlush(c);
    }

    private void guardarServicios(int idCita, List<Tramo> tramos) {
        for (Tramo t : tramos) {
            CitaServicioEntity s = new CitaServicioEntity();
            s.setIdCita(idCita);
            s.setIdServicio(t.idServicio());
            s.setIdEmpleado(t.idEmpleado());
            s.setInicio(t.inicio());
            s.setFin(t.fin());
            servicioRepo.save(s);
        }
        servicioRepo.flush();
    }

    private static String nombre(CitaDTO c) {
        return c.cliente().apellido() == null ? c.cliente().nombre() : c.cliente().nombre() + " " + c.cliente().apellido();
    }

    private static String cuando(CitaDTO c) {
        return c.inicio().format(DIA) + " a las " + c.inicio().format(HORA);
    }

    private static String servicios(CitaDTO c) {
        return c.servicios().size() == 1 ? "1 servicio" : c.servicios().size() + " servicios";
    }

    private static Map<String, Object> datosBitacora(CitaDTO c) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("idCliente", c.cliente().idCliente());
        datos.put("notas", c.notas());
        datos.put("servicios", c.servicios().stream().map(CitaService::tramo).toList());
        return datos;
    }

    private static String tramo(ServicioCitaDTO s) {
        return s.nombreServicio() + (s.empleado() == null ? " sin estilista" : " con " + s.empleado())
                + ", " + s.inicio().format(DIA) + " " + s.inicio().format(HORA) + " a " + s.fin().format(HORA);
    }
}

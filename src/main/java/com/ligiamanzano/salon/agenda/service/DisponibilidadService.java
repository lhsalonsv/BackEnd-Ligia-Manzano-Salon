package com.ligiamanzano.salon.agenda.service;

import com.ligiamanzano.salon.agenda.dto.CitaRequest;
import com.ligiamanzano.salon.agenda.dto.ServicioCitaRequest;
import com.ligiamanzano.salon.agenda.repository.DisponibilidadRepository;
import com.ligiamanzano.salon.agenda.repository.DisponibilidadRepository.Choque;
import com.ligiamanzano.salon.agenda.repository.DisponibilidadRepository.Empleada;
import com.ligiamanzano.salon.agenda.repository.DisponibilidadRepository.Servicio;
import com.ligiamanzano.salon.common.exception.ConflictoException;
import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.common.util.Texto;
import com.ligiamanzano.salon.configuracion.dto.HorarioSalonDTO;
import com.ligiamanzano.salon.configuracion.service.ConfiguracionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class DisponibilidadService {

    private static final int NOTAS_MAX = 300;
    private static final long MINUTOS_MIN = 5;
    private static final long MINUTOS_MAX = 600;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("H:mm");

    public record Tramo(int idServicio, Integer idEmpleado, String empleada, Instant inicio, Instant fin) {}

    private final DisponibilidadRepository repo;
    private final ConfiguracionService configuracion;

    public List<Tramo> revisar(CitaRequest dto, Integer idCitaPropia) {
        Map<String, String> campos = new LinkedHashMap<>();
        if (dto.idCliente() == null) {
            campos.put("cliente", "Elija la clienta.");
        } else {
            repo.cliente(dto.idCliente()).ifPresentOrElse(
                    c -> { if (!c.activo()) campos.put("cliente", "Esa clienta está inactiva."); },
                    () -> campos.put("cliente", "Esa clienta no existe."));
        }
        String notas = Texto.limpio(dto.notas());
        if (notas != null && notas.length() > NOTAS_MAX) campos.put("notas", "Hasta 300 caracteres.");
        List<ServicioCitaRequest> servicios = dto.servicios() == null ? List.of() : dto.servicios();
        if (servicios.isEmpty()) campos.put("servicios", "Agregue al menos un servicio.");

        List<HorarioSalonDTO> horario = configuracion.listarHorarioSalon();
        LocalDate diaDeLaCita = null;
        List<Tramo> tramos = new ArrayList<>();
        for (int i = 0; i < servicios.size(); i++) {
            ServicioCitaRequest s = servicios.get(i);
            Optional<Servicio> servicio = s.idServicio() == null ? Optional.empty() : repo.servicio(s.idServicio());
            if (servicio.isEmpty() || !servicio.get().activo()) {
                campos.put("servicio-" + i, s.idServicio() == null ? "Elija el servicio."
                        : servicio.isEmpty() ? "Ese servicio no existe." : "Ese servicio está inactivo.");
            }
            if (s.inicio() == null || s.fin() == null) {
                campos.put("inicio-" + i, "Escriba la hora de inicio y de fin.");
                continue;
            }
            OffsetDateTime inicio = Fechas.local(s.inicio());
            OffsetDateTime fin = Fechas.local(s.fin());
            LocalDate dia = inicio.toLocalDate();
            if (diaDeLaCita == null) diaDeLaCita = dia;
            long minutos = Duration.between(inicio, fin).toMinutes();
            String problemaHora = dia.isBefore(Fechas.hoy())
                    ? "La cita no puede quedar en un día que ya pasó."
                    : problemaDeHorario(inicio, fin, diaDeLaCita, horario);
            if (problemaHora != null) {
                campos.put("inicio-" + i, problemaHora);
            } else if (minutos < MINUTOS_MIN || minutos > MINUTOS_MAX) {
                campos.put("duracion-" + i, "La duración va de 5 a 600 minutos.");
            }
            String empleada = null;
            if (s.idEmpleado() != null) {
                Optional<Empleada> e = repo.empleada(s.idEmpleado(), dia);
                if (e.isEmpty()) {
                    campos.put("empleado-" + i, "Esa estilista no existe.");
                } else if (!e.get().trabaja()) {
                    campos.put("empleado-" + i, e.get().nombre() + " ya no trabaja en el salón.");
                } else {
                    empleada = e.get().nombre();
                    if (servicio.isPresent() && !repo.tieneEspecialidad(s.idEmpleado(), servicio.get().idEspecialidad())) {
                        campos.put("empleado-" + i, empleada + " no tiene la especialidad de " + servicio.get().nombre() + ".");
                    } else if (fin.isAfter(inicio) && dia.equals(fin.toLocalDate()) && !repo.trabajaEnEseTramo(s.idEmpleado(),
                            (short) dia.getDayOfWeek().getValue(), inicio.toLocalTime(), fin.toLocalTime())) {
                        campos.put("empleado-" + i, empleada + " no trabaja de " + inicio.format(HORA) + " a " + fin.format(HORA) + " ese día.");
                    }
                }
            }
            tramos.add(new Tramo(s.idServicio() == null ? 0 : s.idServicio(), s.idEmpleado(), empleada, inicio.toInstant(), fin.toInstant()));
        }
        if (!campos.isEmpty()) {
            throw new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS", campos);
        }
        revisarChoques(tramos, idCitaPropia);
        return tramos;
    }

    private static String problemaDeHorario(OffsetDateTime inicio, OffsetDateTime fin, LocalDate diaDeLaCita,
                                            List<HorarioSalonDTO> horario) {
        LocalDate dia = inicio.toLocalDate();
        if (!dia.equals(fin.toLocalDate())) return "El servicio tiene que empezar y terminar el mismo día.";
        if (!dia.equals(diaDeLaCita)) return "Todos los servicios de la cita van el mismo día.";
        short semana = (short) dia.getDayOfWeek().getValue();
        HorarioSalonDTO h = horario.stream().filter(x -> x.diaSemana() == semana).findFirst().orElse(null);
        if (h == null || !h.abierto()) return "El salón cierra ese día.";
        LocalTime desde = inicio.toLocalTime();
        LocalTime hasta = fin.toLocalTime();
        if (desde.isBefore(h.horaAbre()) || hasta.isAfter(h.horaCierra())) {
            return "Fuera del horario del salón (" + h.horaAbre().format(HORA) + " a " + h.horaCierra().format(HORA) + ").";
        }
        return null;
    }

    private void revisarChoques(List<Tramo> tramos, Integer idCitaPropia) {
        Map<String, String> campos = new LinkedHashMap<>();
        for (int i = 0; i < tramos.size(); i++) {
            Tramo t = tramos.get(i);
            if (t.idEmpleado() == null) continue;
            for (int j = 0; j < i; j++) {
                Tramo otro = tramos.get(j);
                if (t.idEmpleado().equals(otro.idEmpleado()) && t.inicio().isBefore(otro.fin()) && otro.inicio().isBefore(t.fin())) {
                    campos.put("empleado-" + i, t.empleada() + " ya tiene otro servicio de esta cita de "
                            + hora(otro.inicio()) + " a " + hora(otro.fin()) + ".");
                    break;
                }
            }
            if (campos.containsKey("empleado-" + i)) continue;
            Optional<Choque> choque = repo.choque(t.idEmpleado(), Fechas.local(t.inicio()), Fechas.local(t.fin()), idCitaPropia);
            if (choque.isPresent()) {
                Choque c = choque.get();
                campos.put("empleado-" + i, t.empleada() + " ya tiene a " + c.cliente()
                        + " de " + hora(c.inicio()) + " a " + hora(c.fin()) + ".");
            }
        }
        if (!campos.isEmpty()) {
            throw new ConflictoException(campos.values().iterator().next(), "HORARIO_OCUPADO", campos);
        }
    }

    static String hora(Instant instante) {
        return Fechas.local(instante).format(HORA);
    }
}

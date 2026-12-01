package com.ligiamanzano.salon.agenda.service;

import com.ligiamanzano.salon.agenda.dto.AgendaDTO;
import com.ligiamanzano.salon.agenda.dto.CitaDTO;
import com.ligiamanzano.salon.agenda.dto.HorarioDiaDTO;
import com.ligiamanzano.salon.agenda.repository.CitaConsultaRepository;
import com.ligiamanzano.salon.common.exception.RecursoNoEncontradoException;
import com.ligiamanzano.salon.configuracion.service.ConfiguracionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CitaService {

    private final CitaConsultaRepository consultas;
    private final ConfiguracionService configuracion;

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
}

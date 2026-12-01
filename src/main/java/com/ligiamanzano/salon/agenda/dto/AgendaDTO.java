package com.ligiamanzano.salon.agenda.dto;

import java.time.LocalDate;
import java.util.List;

public record AgendaDTO(
        LocalDate fecha,
        HorarioDiaDTO horario,
        List<EstilistaDTO> estilistas,
        List<CitaDTO> citas
) {}

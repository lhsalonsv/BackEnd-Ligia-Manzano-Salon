package com.ligiamanzano.salon.agenda.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record ServicioCitaDTO(
        Integer idCitaServicio,
        Integer idServicio,
        String nombreServicio,
        BigDecimal precio,
        Integer idEmpleado,
        String empleado,
        OffsetDateTime inicio,
        OffsetDateTime fin
) {}

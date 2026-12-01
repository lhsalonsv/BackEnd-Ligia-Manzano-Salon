package com.ligiamanzano.salon.agenda.dto;

import java.time.OffsetDateTime;

public record ServicioCitaRequest(
        Integer idServicio,
        Integer idEmpleado,
        OffsetDateTime inicio,
        OffsetDateTime fin
) {}

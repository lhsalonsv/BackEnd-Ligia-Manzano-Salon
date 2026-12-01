package com.ligiamanzano.salon.agenda.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record CitaDTO(
        Integer idCita,
        String estado,
        String notas,
        Integer idVenta,
        ClienteCitaDTO cliente,
        OffsetDateTime inicio,
        OffsetDateTime fin,
        List<ServicioCitaDTO> servicios
) {}

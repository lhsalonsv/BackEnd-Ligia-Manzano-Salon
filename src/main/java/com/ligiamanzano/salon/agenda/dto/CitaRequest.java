package com.ligiamanzano.salon.agenda.dto;

import java.util.List;

public record CitaRequest(
        Integer idCliente,
        String notas,
        List<ServicioCitaRequest> servicios
) {}

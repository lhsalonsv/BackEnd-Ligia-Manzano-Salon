package com.ligiamanzano.salon.facturacion.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record ContingenciaAbiertaDTO(
        OffsetDateTime inicio,
        OffsetDateTime fin,
        Short tipoContingencia,
        String motivo,
        long documentos,
        BigDecimal total,
        OffsetDateTime eventoRecibido,
        OffsetDateTime venceEvento,
        OffsetDateTime venceLote
) {}

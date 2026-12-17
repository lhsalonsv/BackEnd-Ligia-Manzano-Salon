package com.ligiamanzano.salon.planilla.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record ComisionMovimientoDTO(
        Integer idComision,
        OffsetDateTime fecha,
        String descripcion,
        String tipo,
        String motivo,
        int cantidad,
        BigDecimal baseSinIva,
        BigDecimal porcentaje,
        BigDecimal monto
) {}

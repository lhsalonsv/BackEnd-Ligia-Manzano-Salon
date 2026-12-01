package com.ligiamanzano.salon.reportes.dto;

import java.math.BigDecimal;

public record VentasPersonaDTO(
        Integer idEmpleado,
        String nombre,
        long servicios,
        BigDecimal montoServicios,
        long productos,
        BigDecimal montoProductos
) {}

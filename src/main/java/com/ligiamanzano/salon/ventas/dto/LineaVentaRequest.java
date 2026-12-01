package com.ligiamanzano.salon.ventas.dto;

import java.math.BigDecimal;

public record LineaVentaRequest(
        Integer idServicio,
        Integer idProducto,
        Integer cantidad,
        BigDecimal precioUnitario,
        Integer idEmpleado
) {}

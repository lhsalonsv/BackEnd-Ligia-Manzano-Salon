package com.ligiamanzano.salon.ventas.dto;

import java.math.BigDecimal;

public record LineaVentaRequest(
        Integer idServicio,
        Integer idProducto,
        Integer cantidad,
        BigDecimal precioUnitario,
        Integer idEmpleado,
        Integer idPromocion,
        String descuentoTipo,
        BigDecimal descuentoValor,
        String motivoDescuento
) {
    public boolean traeDescuento() {
        return idPromocion != null || descuentoTipo != null || descuentoValor != null || motivoDescuento != null;
    }
}

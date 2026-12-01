package com.ligiamanzano.salon.ventas.dto;

import java.math.BigDecimal;

public record VentaDTO(
        Integer idVenta,
        String tipoDte,
        BigDecimal subtotalSinIva,
        BigDecimal iva,
        BigDecimal descuento,
        BigDecimal total,
        BigDecimal cambio,
        DteVentaDTO dte
) {}

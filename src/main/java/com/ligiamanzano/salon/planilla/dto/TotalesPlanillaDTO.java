package com.ligiamanzano.salon.planilla.dto;

import java.math.BigDecimal;

public record TotalesPlanillaDTO(
        BigDecimal serviciosSinIva,
        BigDecimal comisionServicios,
        int productosVendidos,
        BigDecimal comisionProductos,
        BigDecimal salario,
        BigDecimal vacacion,
        BigDecimal comisiones,
        BigDecimal devengado,
        BigDecimal isss,
        BigDecimal afp,
        BigDecimal renta,
        BigDecimal otrosDescuentos,
        BigDecimal liquido
) {}

package com.ligiamanzano.salon.planilla.dto;

import java.math.BigDecimal;

public record FilaPlanillaDTO(
        Integer idEmpleado,
        String nombre,
        String puesto,
        BigDecimal sueldoBaseMensual,
        boolean cotizaIsss,
        BigDecimal serviciosSinIva,
        BigDecimal comisionServicios,
        int productosVendidos,
        BigDecimal comisionProductos,
        int diasSistema,
        int diasTrabajados,
        BigDecimal salario,
        BigDecimal vacacion,
        BigDecimal comisiones,
        BigDecimal devengado,
        BigDecimal isss,
        BigDecimal afp,
        String afpAdministradora,
        BigDecimal renta,
        BigDecimal rentaSistema,
        boolean rentaManual,
        BigDecimal otrosDescuentos,
        BigDecimal liquido,
        AjustePlanillaDTO ajuste
) {}

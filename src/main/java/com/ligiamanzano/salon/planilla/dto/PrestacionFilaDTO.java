package com.ligiamanzano.salon.planilla.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PrestacionFilaDTO(
        Integer idEmpleado,
        String nombre,
        String puesto,
        LocalDate fechaIngreso,
        BigDecimal sueldoBaseMensual,
        int diasComputados,
        BigDecimal factor,
        boolean completo,
        BigDecimal monto,
        boolean aplica,
        String estado,
        LocalDate fechaPago
) {}

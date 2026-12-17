package com.ligiamanzano.salon.planilla.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PagoPrestacionRequest(
        @NotNull(message = "Elija AGUINALDO o QUINCENA_25") String tipo,
        @NotNull(message = "Escriba el año") Integer anio,
        @NotNull(message = "Escriba la fecha de pago") LocalDate fechaPago,
        @NotNull(message = "Falta el total que se revisó") BigDecimal total
) {}

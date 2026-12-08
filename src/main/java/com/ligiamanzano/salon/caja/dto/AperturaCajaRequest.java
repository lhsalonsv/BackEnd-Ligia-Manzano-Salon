package com.ligiamanzano.salon.caja.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record AperturaCajaRequest(
        @NotNull(message = "Escribe el fondo inicial") @DecimalMin(value = "0.00", message = "No puede ser negativo")
        @DecimalMax(value = "2000.00", message = "El fondo inicial no puede pasar de $2,000.00")
        @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales") BigDecimal fondoInicial
) {}

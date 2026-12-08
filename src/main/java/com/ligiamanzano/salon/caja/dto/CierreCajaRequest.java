package com.ligiamanzano.salon.caja.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CierreCajaRequest(
        @NotNull(message = "Escriba el efectivo contado") @DecimalMin(value = "0.00", message = "No puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales") BigDecimal efectivoContado
) {}

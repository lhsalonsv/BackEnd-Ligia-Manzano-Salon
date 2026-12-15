package com.ligiamanzano.salon.compras.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LiquidacionTarjetaRequest(
        @NotNull(message = "Escriba la fecha") @PastOrPresent(message = "No puede ser una fecha futura") LocalDate fecha,
        @NotNull(message = "Elija el banco") Integer idProveedor,
        @NotBlank(message = "Escriba el número del documento") @Size(max = 40, message = "Hasta 40 caracteres") String numeroDocumento,
        @NotBlank(message = "Escriba el código de generación")
        @Pattern(regexp = "^[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}$", message = "El código de generación tiene 36 caracteres") String codigoGeneracion,
        @Pattern(regexp = "^\\s*([A-Za-z0-9]{40})?\\s*$", message = "El sello tiene 40 letras y números") String selloRecibido,
        @NotNull(message = "Elija el mes en que se declara") LocalDate periodoIva,
        @NotNull(message = "Escriba lo liquidado") @DecimalMin(value = "0.01", message = "Tiene que ser mayor que 0")
        @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales") BigDecimal montoLiquidado,
        @NotNull(message = "Escriba el monto sujeto") @DecimalMin(value = "0.01", message = "Tiene que ser mayor que 0")
        @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales") BigDecimal montoSujeto,
        @DecimalMin(value = "0.00", message = "No puede ser negativo") @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales") BigDecimal anticipoIva,
        @DecimalMin(value = "0.00", message = "No puede ser negativo") @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales") BigDecimal comisionTotal,
        @NotNull(message = "Escriba lo depositado") @DecimalMin(value = "0.00", message = "No puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales") BigDecimal montoDepositado,
        @NotBlank(message = "Elija la cuenta del banco") @Size(max = 12, message = "Hasta 12 caracteres") String codigoCuentaBanco,
        Integer idCompraComision
) {}

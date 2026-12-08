package com.ligiamanzano.salon.servicios.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record ServicioRequest(
        @Size(max = 25, message = "Hasta 25 letras, números o guiones")
        @Pattern(regexp = "^\\s*[A-Za-z0-9-]*\\s*$", message = "Hasta 25 letras, números o guiones") String codigo,
        @NotBlank(message = "Escriba el nombre") @Size(max = 80, message = "Hasta 80 caracteres") String nombreServicio,
        @NotNull(message = "Elija la especialidad") Integer idEspecialidad,
        @Size(max = 300, message = "Hasta 300 caracteres") String descripcion,
        @Min(value = 5, message = "Mínimo 5 minutos") @Max(value = 600, message = "Máximo 600 minutos") Short duracionMin,
        @NotNull(message = "Escriba el precio")
        @DecimalMin(value = "0.00", message = "No puede ser negativo")
        @DecimalMax(value = "9999.99", message = "El precio no puede pasar de $9,999.99")
        @Digits(integer = 4, fraction = 2, message = "Hasta 2 decimales") BigDecimal precio,
        boolean precioDesde
) {}

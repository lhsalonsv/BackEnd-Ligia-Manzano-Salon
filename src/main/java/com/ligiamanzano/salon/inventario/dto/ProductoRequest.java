package com.ligiamanzano.salon.inventario.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record ProductoRequest(
        @NotBlank(message = "Escribe el nombre")
        @Size(max = 100, message = "Hasta 100 caracteres")
        String nombreProducto,
        @Size(max = 25, message = "Hasta 25 caracteres")
        @Pattern(regexp = "^\\s*[A-Za-z0-9-]*\\s*$", message = "Solo letras, números y guiones")
        String codigo,
        @Size(max = 300, message = "Hasta 300 caracteres")
        String descripcion,
        @NotNull(message = "Elige la marca")
        Integer idMarca,
        @NotNull(message = "Elige la categoría")
        Integer idCategoria,
        @NotNull(message = "Elige la unidad de medida")
        Short codUnidadMedida,
        @NotNull(message = "Escribe el precio")
        @DecimalMin(value = "0.00", message = "No puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales y 10 cifras")
        BigDecimal precioVenta,
        @NotNull(message = "Escribe la comisión")
        @DecimalMin(value = "0.00", message = "No puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales y 10 cifras")
        BigDecimal comisionFija,
        @NotNull(message = "Escribe el mínimo")
        @Min(value = 0, message = "No puede ser negativo")
        Integer stockMinimo,
        boolean activo
) {}

package com.ligiamanzano.salon.inventario.dto;

import jakarta.validation.constraints.*;

public record AjusteRequest(
        @NotBlank(message = "Elige el tipo de ajuste")
        @Pattern(regexp = "^(DANADO|USO_SALON|CONTEO)$", message = "Tipo de ajuste no válido")
        String tipo,
        @NotNull(message = "Escribe la cantidad")
        @Min(value = 0, message = "No puede ser negativa")
        Integer cantidad,
        @NotBlank(message = "Escribe el motivo")
        @Size(max = 150, message = "Hasta 150 caracteres")
        String motivo
) {}

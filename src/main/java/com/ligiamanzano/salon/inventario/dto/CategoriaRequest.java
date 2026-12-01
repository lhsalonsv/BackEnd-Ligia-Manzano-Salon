package com.ligiamanzano.salon.inventario.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoriaRequest(
        @NotBlank(message = "Escribe la categoría") @Size(max = 40, message = "Hasta 40 caracteres") String nombreCategoria
) {}

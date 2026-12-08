package com.ligiamanzano.salon.inventario.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MarcaRequest(@NotBlank(message = "Escriba la marca") @Size(max = 60, message = "Hasta 60 caracteres") String nombreMarca) {}

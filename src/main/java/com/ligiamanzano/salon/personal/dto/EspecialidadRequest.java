package com.ligiamanzano.salon.personal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EspecialidadRequest(
        @NotBlank(message = "Escribe la especialidad") @Size(max = 40, message = "Hasta 40 caracteres") String nombreEspecialidad
) {}

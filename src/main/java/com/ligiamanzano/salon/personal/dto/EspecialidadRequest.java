package com.ligiamanzano.salon.personal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EspecialidadRequest(
        @NotBlank(message = "Escribe la especialidad") @Size(max = 40, message = "Hasta 40 caracteres") String nombreEspecialidad,
        @Pattern(regexp = "^\\s*([A-UW-Za-uw-z])?\\s*$", message = "Una letra de la A a la Z, sin la V (es de los productos)") String letra
) {}

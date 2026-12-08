package com.ligiamanzano.salon.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CambioContrasenaRequest(
        @NotBlank(message = "Escriba la contraseña") @Size(max = 64, message = "Hasta 64 caracteres")
        String contrasenaActual,
        @NotBlank(message = "Escriba la contraseña") @Size(max = 64, message = "Hasta 64 caracteres")
        String contrasenaNueva
) {}

package com.ligiamanzano.salon.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Escribe tu usuario") @Size(max = 50, message = "Hasta 50 caracteres") String nombreUsuario,
        @NotBlank(message = "Escribe tu contraseña") @Size(max = 64, message = "Hasta 64 caracteres") String contrasena
) {}

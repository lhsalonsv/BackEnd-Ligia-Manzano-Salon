package com.ligiamanzano.salon.usuarios.dto;

import jakarta.validation.constraints.*;

public record UsuarioEdicionRequest(
        @NotBlank(message = "Escriba el nombre completo") @Size(max = 150, message = "Hasta 150 caracteres") String nombreCompleto,
        @NotBlank(message = "Elija el rol") @Pattern(regexp = "^(ADMINISTRADOR|RECEPCIONISTA|CONTADOR|AUDITOR)$", message = "Rol no válido") String rol,
        Integer idEmpleado
) {}

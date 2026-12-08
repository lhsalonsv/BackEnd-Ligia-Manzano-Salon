package com.ligiamanzano.salon.clientes.dto;

import jakarta.validation.constraints.*;

public record ClienteRequest(
        @NotBlank(message = "Escribe el nombre") @Size(max = 80, message = "Hasta 80 caracteres") String nombre,
        @Size(max = 80, message = "Hasta 80 caracteres") String apellido,
        @NotBlank(message = "Escribe el teléfono")
        @Pattern(regexp = "^(\\d{4}-\\d{4}|\\+\\d{8,15})$", message = "Usa 7000-0000 o +código y número") String telefono,
        @Email(message = "Correo no válido") @Size(max = 100, message = "Hasta 100 caracteres") String correo,
        @Min(value = 1, message = "El día va de 1 a 31") @Max(value = 31, message = "El día va de 1 a 31") Short diaCumple,
        @Min(value = 1, message = "El mes va de 1 a 12") @Max(value = 12, message = "El mes va de 1 a 12") Short mesCumple,
        @Size(max = 300, message = "Hasta 300 caracteres") String alergias,
        String tipoDocumento,
        @Pattern(regexp = "^\\d{8}-\\d$", message = "DUI con formato 00000000-0") String numDocumento,
        @Size(max = 250, message = "Hasta 250 caracteres") String razonSocial,
        @Size(max = 150, message = "Hasta 150 caracteres") String nombreComercial,
        @Pattern(regexp = "^(\\d{14}|\\d{9})$", message = "NIT de 14 dígitos (o 9 si es DUI homologado)") String nit,
        @Pattern(regexp = "^\\d{2,8}$", message = "NRC de 2 a 8 dígitos") String nrc,
        String codActividad,
        Integer idDistrito,
        @Size(max = 200, message = "Hasta 200 caracteres") String complemento
) {}

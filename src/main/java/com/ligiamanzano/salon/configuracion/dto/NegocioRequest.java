package com.ligiamanzano.salon.configuracion.dto;

import jakarta.validation.constraints.*;

public record NegocioRequest(
        @Size(max = 150, message = "Hasta 150 caracteres") String nombreComercial,
        @NotBlank(message = "Escriba el nombre o razón social") @Size(max = 250, message = "Hasta 250 caracteres") String nombre,
        @NotBlank(message = "Escriba el NIT") @Pattern(regexp = "^(\\d{14}|\\d{9})$", message = "NIT de 14 dígitos (o 9 si es DUI homologado)") String nit,
        @NotBlank(message = "Escriba el NRC") @Pattern(regexp = "^\\d{2,8}$", message = "NRC de 2 a 8 dígitos") String nrc,
        @NotBlank(message = "Elija la actividad económica") @Size(max = 6, message = "Elija una actividad de la lista") String codActividad,
        @NotBlank(message = "Elija el tipo de establecimiento") @Pattern(regexp = "^(01|02|04|07|20)$", message = "Tipo de establecimiento no válido") String tipoEstablecimiento,
        @NotNull(message = "Elija el distrito") Integer idDistrito,
        @NotBlank(message = "Escriba la dirección") @Size(max = 200, message = "Hasta 200 caracteres") String complemento,
        @NotBlank(message = "Escriba el teléfono") @Size(max = 30, message = "Hasta 30 caracteres") String telefono,
        @NotBlank(message = "Escriba el correo") @Email(message = "Correo no válido") @Size(max = 100, message = "Hasta 100 caracteres") String correo,
        @NotBlank(message = "Escriba el código del establecimiento") @Pattern(regexp = "^[MBSP]\\d{3}$", message = "Use una letra M, B, S o P y 3 dígitos (M001)") String codEstable,
        @NotBlank(message = "Escriba el código del punto de venta") @Pattern(regexp = "^P\\d{3}$", message = "Use P y 3 dígitos (P001)") String codPuntoVenta,
        @Pattern(regexp = "^\\s*([A-Za-z0-9]{4})?\\s*$", message = "Exactamente 4 letras o números") String codEstableMH,
        @Pattern(regexp = "^\\s*([A-Za-z0-9]{4})?\\s*$", message = "Exactamente 4 letras o números") String codPuntoVentaMH
) {}

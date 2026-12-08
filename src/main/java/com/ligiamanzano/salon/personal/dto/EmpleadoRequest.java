package com.ligiamanzano.salon.personal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record EmpleadoRequest(
        @NotBlank(message = "Escriba el nombre") @Size(max = 80, message = "Hasta 80 caracteres") String nombreEmpleado,
        @NotBlank(message = "Escriba el apellido") @Size(max = 80, message = "Hasta 80 caracteres") String apellido,
        @NotBlank(message = "Escriba el DUI") @Pattern(regexp = "^\\d{8}-\\d$", message = "DUI con formato 00000000-0") String dui,
        @NotBlank(message = "Escriba el teléfono") @Pattern(regexp = "^(\\d{4}-\\d{4}|\\+\\d{8,15})$", message = "Use 7000-0000 o +código y número") String telefono,
        @Email(message = "Correo no válido") @Size(max = 100, message = "Hasta 100 caracteres") String correoEmpleado,
        @NotNull(message = "Escriba la fecha de ingreso") LocalDate fechaIngreso,
        @NotBlank(message = "Escriba el puesto") @Size(max = 40, message = "Hasta 40 caracteres") String puesto,
        @NotNull(message = "Escriba el sueldo") @DecimalMin(value = "0.00", message = "No puede ser negativo") @Digits(integer = 10, fraction = 2, message = "Hasta 2 decimales y 10 cifras") BigDecimal sueldoBaseMensual,
        boolean recibeComision,
        @Pattern(regexp = "^(CRECER|CONFIA)$", message = "Elija CRECER o CONFIA") String afpAdministradora,
        @Pattern(regexp = "^\\d{12}$", message = "NUP de 12 dígitos") String nupAfp,
        @Pattern(regexp = "^\\d{9}$", message = "ISSS de 9 dígitos") String numeroIsss,
        @NotNull(message = "Elija las especialidades") List<Integer> especialidades,
        @NotNull(message = "Escriba los horarios") List<@Valid HorarioEmpleadoDTO> horarios
) {}

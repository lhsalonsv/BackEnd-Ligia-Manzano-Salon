package com.ligiamanzano.salon.personal.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record BajaRequest(@NotNull(message = "Escriba la fecha de baja") LocalDate fechaBaja) {}

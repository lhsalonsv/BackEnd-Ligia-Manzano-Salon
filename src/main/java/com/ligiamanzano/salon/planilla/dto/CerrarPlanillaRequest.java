package com.ligiamanzano.salon.planilla.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CerrarPlanillaRequest(@NotNull(message = "Falta el total líquido que se revisó") BigDecimal totalLiquido) {}

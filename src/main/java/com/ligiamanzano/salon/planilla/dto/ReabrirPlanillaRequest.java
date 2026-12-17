package com.ligiamanzano.salon.planilla.dto;

import jakarta.validation.constraints.Size;

public record ReabrirPlanillaRequest(@Size(max = 200, message = "Hasta 200 caracteres") String motivo) {}

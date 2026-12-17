package com.ligiamanzano.salon.planilla.dto;

import java.math.BigDecimal;

public record AjustePlanillaRequest(BigDecimal diasTrabajados, Boolean conVacacion, BigDecimal otrosDescuentos, BigDecimal renta, String motivo) {}

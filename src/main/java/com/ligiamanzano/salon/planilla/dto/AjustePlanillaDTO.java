package com.ligiamanzano.salon.planilla.dto;

import java.math.BigDecimal;

public record AjustePlanillaDTO(Integer diasTrabajados, boolean conVacacion, BigDecimal otrosDescuentos, BigDecimal renta, String motivo) {}

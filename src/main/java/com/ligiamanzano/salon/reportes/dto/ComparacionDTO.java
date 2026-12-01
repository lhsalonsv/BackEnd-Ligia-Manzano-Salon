package com.ligiamanzano.salon.reportes.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ComparacionDTO(LocalDate desde, LocalDate hasta, BigDecimal ventas) {}

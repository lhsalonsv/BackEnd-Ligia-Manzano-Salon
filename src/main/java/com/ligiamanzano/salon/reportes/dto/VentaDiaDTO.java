package com.ligiamanzano.salon.reportes.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record VentaDiaDTO(LocalDate fecha, BigDecimal total, boolean abierto) {}

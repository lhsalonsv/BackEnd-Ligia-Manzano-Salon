package com.ligiamanzano.salon.reportes.dto;

import java.math.BigDecimal;

public record MasVendidoDTO(Integer id, String nombre, long veces, BigDecimal monto) {}

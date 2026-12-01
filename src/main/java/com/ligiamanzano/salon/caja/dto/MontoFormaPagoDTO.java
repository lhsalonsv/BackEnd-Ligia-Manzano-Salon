package com.ligiamanzano.salon.caja.dto;

import java.math.BigDecimal;

public record MontoFormaPagoDTO(Short idFormaPago, String nombre, BigDecimal monto) {}

package com.ligiamanzano.salon.ventas.dto;

import java.math.BigDecimal;

public record PagoRequest(
        Short idFormaPago,
        BigDecimal monto,
        String referencia,
        BigDecimal montoRecibido,
        String codigoCuentaBanco
) {}

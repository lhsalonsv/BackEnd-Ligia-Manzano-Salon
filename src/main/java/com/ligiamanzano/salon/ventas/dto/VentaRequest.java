package com.ligiamanzano.salon.ventas.dto;

import java.math.BigDecimal;
import java.util.List;

public record VentaRequest(
        String tipoDte,
        Integer idCliente,
        Integer idCita,
        BigDecimal descuento,
        String motivoDescuento,
        List<LineaVentaRequest> detalle,
        List<PagoRequest> pagos
) {}

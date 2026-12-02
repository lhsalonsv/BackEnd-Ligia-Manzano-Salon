package com.ligiamanzano.salon.facturacion.dto;

import java.util.List;

public record NotaCreditoRequest(String motivo, List<Linea> lineas, Reembolso reembolso) {

    public record Linea(Integer idDetalleVenta, Integer cantidad) {}

    public record Reembolso(Short idFormaPago, String referencia) {}
}

package com.ligiamanzano.salon.facturacion.dto;

import java.math.BigDecimal;
import java.util.List;

public record InvalidacionRequest(Short tipoAnulacion, String motivo, Solicitante solicitante, Integer idClienteReemplazo,
                                  List<Reembolso> reembolsos) {

    public record Solicitante(String nombre, String tipoDocumento, String numDocumento) {}

    public record Reembolso(Short idFormaPago, BigDecimal monto, String referencia) {}
}

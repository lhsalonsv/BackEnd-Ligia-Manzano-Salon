package com.ligiamanzano.salon.caja.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record CajaDTO(
        Integer idCaja,
        OffsetDateTime abiertaEn,
        BigDecimal fondoInicial,
        String usuarioApertura,
        long ventas,
        BigDecimal totalVentas,
        List<MontoFormaPagoDTO> porFormaPago,
        BigDecimal efectivoEsperado,
        OffsetDateTime cierreAutomatico,
        OffsetDateTime cerradaEn
) {
    public CajaDTO conCierreAutomatico(OffsetDateTime hora) {
        return new CajaDTO(idCaja, abiertaEn, fondoInicial, usuarioApertura, ventas, totalVentas, porFormaPago, efectivoEsperado, hora, cerradaEn);
    }
}

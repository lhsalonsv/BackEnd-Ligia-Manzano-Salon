package com.ligiamanzano.salon.caja.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CierreCajaDTO(
        Integer idCaja,
        BigDecimal efectivoEsperado,
        BigDecimal efectivoContado,
        BigDecimal diferencia,
        OffsetDateTime cerradaEn
) {}

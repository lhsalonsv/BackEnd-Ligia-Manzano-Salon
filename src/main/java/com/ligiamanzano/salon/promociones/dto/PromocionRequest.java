package com.ligiamanzano.salon.promociones.dto;

import java.math.BigDecimal;
import java.util.List;

public record PromocionRequest(
        String nombre,
        String tipo,
        BigDecimal valor,
        Integer lleva,
        Integer paga,
        String alcance,
        List<Integer> ids
) {}

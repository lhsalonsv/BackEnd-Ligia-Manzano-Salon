package com.ligiamanzano.salon.promociones.dto;

import java.math.BigDecimal;
import java.util.List;

public record PromocionDTO(
        Integer idPromocion,
        String nombre,
        String tipo,
        BigDecimal valor,
        Short lleva,
        Short paga,
        String alcance,
        List<Integer> ids,
        boolean activo,
        List<PromocionFechaDTO> fechas
) {}

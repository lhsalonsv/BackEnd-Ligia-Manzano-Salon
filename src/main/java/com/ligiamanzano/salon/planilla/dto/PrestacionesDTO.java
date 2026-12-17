package com.ligiamanzano.salon.planilla.dto;

import com.ligiamanzano.salon.configuracion.dto.EmisorEncabezadoDTO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PrestacionesDTO(
        String tipo,
        int anio,
        LocalDate corte,
        LocalDate pagoDesde,
        LocalDate pagoHasta,
        EmisorEncabezadoDTO emisor,
        List<PrestacionFilaDTO> empleados,
        BigDecimal total,
        BigDecimal totalPendiente
) {}

package com.ligiamanzano.salon.reportes.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReporteVentasDTO(
        LocalDate desde,
        LocalDate hasta,
        BigDecimal ventas,
        BigDecimal servicios,
        BigDecimal productos,
        BigDecimal reembolsos,
        BigDecimal gananciaProductos,
        long numeroVentas,
        BigDecimal ticketPromedio,
        ComparacionDTO comparacion,
        List<VentaDiaDTO> porDia,
        List<MontoFormaDTO> formasPago,
        List<VentasPersonaDTO> porPersona,
        MasVendidosDTO masVendidos
) {}

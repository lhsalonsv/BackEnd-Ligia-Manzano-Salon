package com.ligiamanzano.salon.contabilidad.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;

public record ConfigContableDTO(
        String ctaUtilidadEjercicio,
        String ctaUtilidadesAnteriores,
        String ctaPerdidaEjercicio,
        String ctaPerdidasAnteriores,
        String ctaPerdidasGanancias,
        String ctaReservaLegal,
        String ctaClientes,
        String ctaProveedores,
        @NotBlank(message = "Elija un tipo de partida activo") String tipoPartidaVentas,
        @NotBlank(message = "Elija un tipo de partida activo") String tipoPartidaCompras,
        @NotBlank(message = "Elija Detalle o Resumen") @Pattern(regexp = "^(DETALLE|RESUMEN)$", message = "Elija Detalle o Resumen") String modoVentas,
        @NotBlank(message = "Elija Detalle o Resumen") @Pattern(regexp = "^(DETALLE|RESUMEN)$", message = "Elija Detalle o Resumen") String modoCompras,
        LocalDate fechaInicio,
        String ctaCaja,
        String ctaIngresoVentas,
        String ctaComprasProductos,
        String ctaIvaDebitoCcf,
        String ctaIvaDebitoCf,
        String ctaIvaCredito,
        String ctaIvaPercibido,
        String ctaIvaRetenido,
        String ctaAnticipoIva,
        String ctaRemanenteIva,
        String ctaIvaPorPagar,
        String ctaPagoCuenta,
        String ctaPagoCuentaPorPagar,
        String ctaSueldos,
        String ctaVacaciones,
        String ctaComisiones,
        String ctaIsssLaboral,
        String ctaAfpLaboral,
        String ctaRentaRetenida,
        String ctaOtrosDescuentos,
        String ctaSalariosPorPagar,
        String ctaCapitalSocial,
        String ctaGastoIsr
) {}

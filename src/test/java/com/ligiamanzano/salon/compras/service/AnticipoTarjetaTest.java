package com.ligiamanzano.salon.compras.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AnticipoTarjetaTest {

    @Test
    void esElDosPorCientoConMedioCentavoHaciaArriba() {
        assertEquals(new BigDecimal("14.91"), LiquidacionTarjetaService.anticipo(new BigDecimal("745.58")));
        assertEquals(new BigDecimal("1.66"), LiquidacionTarjetaService.anticipo(new BigDecimal("83.19")));
        assertEquals(new BigDecimal("0.21"), LiquidacionTarjetaService.anticipo(new BigDecimal("10.62")));
        assertEquals(new BigDecimal("0.01"), LiquidacionTarjetaService.anticipo(new BigDecimal("0.25")));
        assertEquals(new BigDecimal("0.00"), LiquidacionTarjetaService.anticipo(new BigDecimal("0.24")));
    }
}

package com.ligiamanzano.salon.facturacion.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IvaItemTest {

    @Test
    void elIvaRedondeadoSeQuedaComoEsta() {
        assertEquals(new BigDecimal("0.58"), DteService.ivaItem(new BigDecimal("5.00"), new BigDecimal("0.58")));
        assertEquals(new BigDecimal("0.00"), DteService.ivaItem(new BigDecimal("0.00"), new BigDecimal("0.00")));
    }

    @Test
    void siRedondeadoDaCeroVaElIvaExactoConOchoDecimales() {
        assertEquals(new BigDecimal("0.00115044"), DteService.ivaItem(new BigDecimal("0.01"), new BigDecimal("0.00")));
        assertEquals(new BigDecimal("0.00460177"), DteService.ivaItem(new BigDecimal("0.04"), new BigDecimal("0.00")));
    }
}

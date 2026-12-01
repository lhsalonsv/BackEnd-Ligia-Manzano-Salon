package com.ligiamanzano.salon.facturacion.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NumeroALetrasTest {

    private static String letras(String monto) {
        return NumeroALetras.dolares(new BigDecimal(monto));
    }

    @Test
    void montosDelSalon() {
        assertEquals("VEINTE 00/100 USD", letras("20.00"));
        assertEquals("VEINTICUATRO 99/100 USD", letras("24.99"));
        assertEquals("CINCUENTA Y CINCO 00/100 USD", letras("55"));
        assertEquals("NOVENTA Y UNO 00/100 USD", letras("91.00"));
        assertEquals("CERO 75/100 USD", letras("0.75"));
    }

    @Test
    void centenasMilesYMillones() {
        assertEquals("CIEN 00/100 USD", letras("100"));
        assertEquals("CIENTO VEINTIUNO 50/100 USD", letras("121.50"));
        assertEquals("DOSCIENTOS UNO 00/100 USD", letras("201"));
        assertEquals("MIL 00/100 USD", letras("1000"));
        assertEquals("VEINTIÚN MIL CUATROCIENTOS 00/100 USD", letras("21400"));
        assertEquals("CIENTO UN MIL 00/100 USD", letras("101000"));
        assertEquals("UN MILLÓN QUINIENTOS MIL 00/100 USD", letras("1500000"));
        assertEquals("DOS MILLONES 00/100 USD", letras("2000000"));
    }
}

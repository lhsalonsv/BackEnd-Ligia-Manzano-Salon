package com.ligiamanzano.salon.facturacion;

import org.junit.jupiter.api.Test;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EsquemasDteTest {

    @Test
    void unaFacturaIncompletaNoPasa() throws Exception {
        String errores = EsquemasDte.errores("{ \"identificacion\": { \"version\": 2, \"tipoDte\": \"01\" }, \"extension\": null }");
        assertThat(errores, not(""));
        assertThat(errores, containsString("emisor"));
        assertThat(errores, containsString("extension"));
    }

    @Test
    void unCreditoFiscalSinReceptorNoPasa() throws Exception {
        String errores = EsquemasDte.errores("{ \"identificacion\": { \"version\": 4, \"tipoDte\": \"03\" }, \"receptor\": null }");
        assertThat(errores, containsString("receptor"));
    }

    @Test
    void unaVersionSinEsquema() throws Exception {
        assertEquals("Sin esquema para tipoDte-version 01-1", EsquemasDte.errores("{ \"identificacion\": { \"version\": 1, \"tipoDte\": \"01\" } }"));
    }
}

package com.ligiamanzano.salon.facturacion;

import com.ligiamanzano.salon.facturacion.service.DocumentoReceptor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DocumentoReceptorTest {

    @Test
    void elDuiVaComoNitDeNueveDigitos() {
        DocumentoReceptor d = new DocumentoReceptor(true, true);
        assertEquals("36", d.tipo("13"));
        assertEquals("085086447", d.numero("13", "08508644-7"));
        assertEquals("36", d.tipo("36"));
        assertEquals("06141234567890", d.numero("36", "06141234567890"));
    }

    @Test
    void sinElInterruptorElDuiVaConTipo13YSinGuion() {
        DocumentoReceptor d = new DocumentoReceptor(false, false);
        assertEquals("13", d.tipo("13"));
        assertEquals("085086447", d.numero("13", "08508644-7"));
    }

    @Test
    void conGuionElDuiVaConTipo13ComoEnClientes() {
        DocumentoReceptor d = new DocumentoReceptor(false, true);
        assertEquals("13", d.tipo("13"));
        assertEquals("08508644-7", d.numero("13", "08508644-7"));
        assertEquals("08508644-7", d.numero("13", "085086447"));
        assertEquals("36", d.tipo("36"));
        assertEquals("06141234567890", d.numero("36", "06141234567890"));
    }
}

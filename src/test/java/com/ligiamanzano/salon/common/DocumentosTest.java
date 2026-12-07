package com.ligiamanzano.salon.common;

import com.ligiamanzano.salon.common.util.Documentos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentosTest {

    @Test
    void elDuiLlevaSuDigitoVerificador() {
        assertTrue(Documentos.duiValido("00016297-5"));
        assertTrue(Documentos.duiValido("21415455-4"));
        assertTrue(Documentos.duiValido("00000001-8"));
        assertFalse(Documentos.duiValido("21415455-1"));
        assertFalse(Documentos.duiValido("00016297-4"));
        assertFalse(Documentos.duiValido("2141545-54"));
        assertFalse(Documentos.duiValido(null));
    }

    @Test
    void elNitDeNueveDigitosEsUnDuiSinGuion() {
        assertTrue(Documentos.nitHomologadoValido("214154554"));
        assertFalse(Documentos.nitHomologadoValido("214154551"));
        assertTrue(Documentos.nitHomologadoValido("06142401191020"));
        assertTrue(Documentos.nitHomologadoValido(null));
    }
}

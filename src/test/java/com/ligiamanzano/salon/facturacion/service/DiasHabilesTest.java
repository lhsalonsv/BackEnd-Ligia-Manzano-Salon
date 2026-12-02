package com.ligiamanzano.salon.facturacion.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class DiasHabilesTest {

    @Test
    void laPascuaDeVariosAnios() {
        assertEquals(LocalDate.of(2024, 3, 31), DiasHabiles.domingoDePascua(2024));
        assertEquals(LocalDate.of(2025, 4, 20), DiasHabiles.domingoDePascua(2025));
        assertEquals(LocalDate.of(2026, 4, 5), DiasHabiles.domingoDePascua(2026));
        assertEquals(LocalDate.of(2027, 3, 28), DiasHabiles.domingoDePascua(2027));
    }

    @Test
    void asuetosYFinesDeSemana() {
        assertFalse(DiasHabiles.esHabil(LocalDate.of(2026, 4, 2)), "Jueves Santo 2026");
        assertFalse(DiasHabiles.esHabil(LocalDate.of(2026, 4, 3)), "Viernes Santo 2026");
        assertFalse(DiasHabiles.esHabil(LocalDate.of(2026, 9, 15)), "15 de septiembre (martes)");
        assertFalse(DiasHabiles.esHabil(LocalDate.of(2026, 12, 5)), "sábado");
        assertTrue(DiasHabiles.esHabil(LocalDate.of(2026, 4, 1)), "Miércoles Santo es hábil");
        assertTrue(DiasHabiles.esHabil(LocalDate.of(2026, 8, 4)), "las fiestas agostinas no cuentan por ahora");
    }

    @Test
    void elDecimoDiaHabilDelMesSiguiente() {
        assertEquals(LocalDate.of(2026, 12, 14), DiasHabiles.decimoHabilDelMesSiguiente(LocalDate.of(2026, 11, 20)));
        assertEquals(LocalDate.of(2026, 4, 16), DiasHabiles.decimoHabilDelMesSiguiente(LocalDate.of(2026, 3, 31)),
                "Semana Santa corre el plazo dos días");
        assertEquals(LocalDate.of(2027, 1, 15), DiasHabiles.decimoHabilDelMesSiguiente(LocalDate.of(2026, 12, 1)),
                "el 1 de enero no cuenta");
        assertEquals(LocalDate.of(2027, 5, 17), DiasHabiles.decimoHabilDelMesSiguiente(LocalDate.of(2027, 4, 30)),
                "el 10 de mayo cae lunes");
    }
}

package com.ligiamanzano.salon.promociones.service;

import com.ligiamanzano.salon.promociones.service.PromocionCalculo.Articulo;
import com.ligiamanzano.salon.promociones.service.PromocionCalculo.Linea;
import com.ligiamanzano.salon.promociones.service.PromocionCalculo.Promocion;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PromocionCalculoTest {

    private static BigDecimal d(String valor) {
        return new BigDecimal(valor);
    }

    private static Promocion promo(String tipo, String valor) {
        return new Promocion(1, "Prueba", tipo, d(valor), null, null, "SERVICIO", Set.of(1));
    }

    private static Promocion llevaPaga(int lleva, int paga) {
        return new Promocion(1, "Prueba", "LLEVA_PAGA", null, (short) lleva, (short) paga, "PRODUCTO", Set.of(1));
    }

    private static Linea l(String precio, int cantidad) {
        return new Linea(d(precio), d(precio), cantidad);
    }

    private static void esperar(Promocion p, List<Linea> lineas, String... descuentos) {
        assertEquals(List.of(descuentos).stream().map(PromocionCalculoTest::d).toList(), PromocionCalculo.descuentos(p, lineas));
    }

    @Test
    void porcentaje() {
        esperar(promo("PORCENTAJE", "20"), List.of(l("25.00", 1), l("12.50", 3)), "5.00", "7.50");
        esperar(promo("PORCENTAJE", "15"), List.of(l("0.70", 1)), "0.11");
    }

    @Test
    void dolaresMenosPorUnidad() {
        esperar(promo("MONTO", "3.00"), List.of(l("12.50", 2)), "6.00");
        esperar(promo("MONTO", "3.00"), List.of(l("3.00", 1), l("2.00", 1)), "0.00", "0.00");
    }

    @Test
    void precioEspecialRebajaLoMismoAunqueSeCobreMas() {
        Promocion p = promo("PRECIO_ESPECIAL", "30.00");
        esperar(p, List.of(new Linea(d("60.00"), d("45.00"), 1)), "15.00");
        esperar(p, List.of(l("30.00", 1), l("25.00", 2)), "0.00", "0.00");
    }

    @Test
    void dosPorUno() {
        Promocion p = llevaPaga(2, 1);
        esperar(p, List.of(l("5.00", 1)), "0.00");
        esperar(p, List.of(l("5.00", 2)), "5.00");
        esperar(p, List.of(l("5.00", 3)), "5.00");
        esperar(p, List.of(l("5.00", 5)), "10.00");
        esperar(llevaPaga(3, 2), List.of(l("4.00", 7)), "8.00");
    }

    @Test
    void elDosPorUnoSeReparteYLoGratisEsLoMasBarato() {
        esperar(llevaPaga(2, 1), List.of(l("5.00", 1), l("5.00", 1)), "2.50", "2.50");
        esperar(llevaPaga(2, 1), List.of(l("70.00", 1), l("60.00", 1)), "32.31", "27.69");
        esperar(llevaPaga(3, 2), List.of(l("10.00", 1), l("10.00", 1), l("10.00", 1)), "3.33", "3.33", "3.34");
    }

    @Test
    void aQueArticulosCubre() {
        Promocion marca = new Promocion(1, "Prueba", "MONTO", d("1.00"), null, null, "MARCA", Set.of(4, 7));
        assertTrue(marca.cubre(new Articulo(9, 7, null, null)));
        assertFalse(marca.cubre(new Articulo(7, 9, null, null)));
        assertFalse(marca.cubre(new Articulo(null, null, 7, 4)));
        Promocion especialidad = new Promocion(1, "Prueba", "MONTO", d("1.00"), null, null, "ESPECIALIDAD", Set.of(4));
        assertTrue(especialidad.cubre(new Articulo(null, null, 7, 4)));
    }
}

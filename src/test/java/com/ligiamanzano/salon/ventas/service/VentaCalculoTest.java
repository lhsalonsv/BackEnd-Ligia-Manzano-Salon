package com.ligiamanzano.salon.ventas.service;

import com.ligiamanzano.salon.ventas.service.VentaCalculo.Entrada;
import com.ligiamanzano.salon.ventas.service.VentaCalculo.Linea;
import com.ligiamanzano.salon.ventas.service.VentaCalculo.Resultado;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VentaCalculoTest {

    private static final BigDecimal IVA = BigDecimal.valueOf(13);

    private static BigDecimal d(String valor) {
        return new BigDecimal(valor);
    }

    private static Entrada e(String precio, int cantidad) {
        return new Entrada(d(precio), cantidad);
    }

    private static Linea l(String bruto, String descuento, String subtotal, String iva) {
        return new Linea(d(bruto), d(descuento), d(subtotal), d(iva));
    }

    @Test
    void facturaConDescuentoRepartido() {
        Resultado r = VentaCalculo.calcular("01", List.of(e("35.00", 1), e("12.50", 2)), d("5.00"), IVA);
        assertEquals(List.of(
                l("35.00", "2.92", "28.39", "3.69"),
                l("25.00", "2.08", "20.28", "2.64")), r.lineas());
        assertEquals(d("48.67"), r.subtotalSinIva());
        assertEquals(d("6.33"), r.iva());
        assertEquals(d("5.00"), r.descuento());
        assertEquals(d("55.00"), r.total());
        assertEquals(d("60.00"), r.bruto());
    }

    @Test
    void facturaSinDescuento() {
        Resultado r = VentaCalculo.calcular("01", List.of(e("45", 1)), null, IVA);
        assertEquals(List.of(l("45.00", "0.00", "39.82", "5.18")), r.lineas());
        assertEquals(d("45.00"), r.total());
        assertEquals(d("0.00"), r.descuento());
    }

    @Test
    void laUltimaLineaRecibeElRestoDelDescuento() {
        Resultado r = VentaCalculo.calcular("01", List.of(e("10.00", 1), e("10.00", 1), e("10.00", 1)), d("1.00"), IVA);
        assertEquals(List.of(
                l("10.00", "0.33", "8.56", "1.11"),
                l("10.00", "0.33", "8.56", "1.11"),
                l("10.00", "0.34", "8.55", "1.11")), r.lineas());
        assertEquals(d("25.67"), r.subtotalSinIva());
        assertEquals(d("3.33"), r.iva());
        assertEquals(d("29.00"), r.total());
    }

    @Test
    void creditoFiscalConIvaSobreElTotalGravado() {
        Resultado r = VentaCalculo.calcular("03", List.of(e("35.00", 1), e("12.50", 2)), d("5.00"), IVA);
        assertEquals(List.of(
                l("30.97", "2.92", "28.05", "3.65"),
                l("22.12", "2.08", "20.04", "2.60")), r.lineas());
        assertEquals(d("48.09"), r.subtotalSinIva());
        assertEquals(d("6.25"), r.iva());
        assertEquals(d("54.34"), r.total());
    }

    @Test
    void enCreditoFiscalElIvaDeLaUltimaLineaCuadraConElTotal() {
        Resultado r = VentaCalculo.calcular("03", List.of(e("0.06", 1), e("0.06", 1), e("0.06", 1)), d("0"), IVA);
        assertEquals(List.of(
                l("0.05", "0.00", "0.05", "0.01"),
                l("0.05", "0.00", "0.05", "0.01"),
                l("0.05", "0.00", "0.05", "0.00")), r.lineas());
        assertEquals(d("0.02"), r.iva());
        assertEquals(d("0.17"), r.total());
    }

    @Test
    void cadaLineaConSuDescuentoConIva() {
        Resultado factura = VentaCalculo.calcularPorLinea("01", List.of(e("25.00", 1), e("5.00", 2)), List.of(d("7.00"), d("5.50")), IVA);
        assertEquals(List.of(
                l("25.00", "7.00", "15.93", "2.07"),
                l("10.00", "5.50", "3.98", "0.52")), factura.lineas());
        assertEquals(d("12.50"), factura.descuento());
        assertEquals(d("22.50"), factura.total());
        Resultado credito = VentaCalculo.calcularPorLinea("03", List.of(e("25.00", 1)), List.of(d("5.00")), IVA);
        assertEquals(List.of(l("22.12", "4.42", "17.70", "2.30")), credito.lineas());
        assertEquals(d("20.00"), credito.total());
    }
}

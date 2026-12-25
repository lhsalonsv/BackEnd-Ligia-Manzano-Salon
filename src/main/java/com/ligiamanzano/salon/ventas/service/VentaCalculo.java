package com.ligiamanzano.salon.ventas.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class VentaCalculo {

    public static final String FACTURA = "01";
    public static final String CREDITO_FISCAL = "03";

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    public record Entrada(BigDecimal precioUnitario, int cantidad) {}

    public record Linea(BigDecimal bruto, BigDecimal descuento, BigDecimal subtotalSinIva, BigDecimal iva) {

        public BigDecimal total() {
            return subtotalSinIva.add(iva);
        }
    }

    public record Resultado(List<Linea> lineas, BigDecimal subtotalSinIva, BigDecimal iva, BigDecimal descuento, BigDecimal total) {

        public BigDecimal bruto() {
            return lineas.stream().map(Linea::bruto).reduce(CERO, BigDecimal::add);
        }
    }

    private VentaCalculo() {}

    public static Resultado calcular(String tipoDte, List<Entrada> entradas, BigDecimal descuento, BigDecimal ivaPct) {
        List<BigDecimal> brutos = brutos(tipoDte, entradas, ivaPct);
        return totales(tipoDte, brutos, repartir(descuento == null ? CERO : dos(descuento), brutos), ivaPct);
    }

    //los descuentos llegan con IVA, también en crédito fiscal
    public static Resultado calcularPorLinea(String tipoDte, List<Entrada> entradas, List<BigDecimal> descuentosConIva, BigDecimal ivaPct) {
        List<BigDecimal> brutos = brutos(tipoDte, entradas, ivaPct);
        List<BigDecimal> descuentos = new ArrayList<>();
        for (int i = 0; i < brutos.size(); i++) {
            descuentos.add(enBaseDelDocumento(tipoDte, descuentosConIva.get(i), ivaPct).min(brutos.get(i)));
        }
        return totales(tipoDte, brutos, descuentos, ivaPct);
    }

    //la factura lleva los montos con IVA y el crédito fiscal sin IVA
    public static BigDecimal enBaseDelDocumento(String tipoDte, BigDecimal conIva, BigDecimal ivaPct) {
        return FACTURA.equals(tipoDte) ? dos(conIva)
                : dos(conIva.divide(BigDecimal.ONE.add(tasa(ivaPct)), 10, RoundingMode.HALF_UP));
    }

    private static List<BigDecimal> brutos(String tipoDte, List<Entrada> entradas, BigDecimal ivaPct) {
        if (entradas.isEmpty()) {
            throw new IllegalArgumentException("La venta necesita al menos una línea");
        }
        return entradas.stream()
                .map(e -> dos(enBaseDelDocumento(tipoDte, e.precioUnitario(), ivaPct).multiply(BigDecimal.valueOf(e.cantidad()))))
                .toList();
    }

    private static Resultado totales(String tipoDte, List<BigDecimal> brutos, List<BigDecimal> descuentos, BigDecimal ivaPct) {
        BigDecimal tasa = tasa(ivaPct);
        BigDecimal divisor = BigDecimal.ONE.add(tasa);
        List<Linea> lineas = new ArrayList<>();
        if (FACTURA.equals(tipoDte)) {
            for (int i = 0; i < brutos.size(); i++) {
                BigDecimal neto = brutos.get(i).subtract(descuentos.get(i));
                BigDecimal subtotal = dos(neto.divide(divisor, 10, RoundingMode.HALF_UP));
                lineas.add(new Linea(brutos.get(i), descuentos.get(i), subtotal, neto.subtract(subtotal)));
            }
        } else {
            List<BigDecimal> gravados = new ArrayList<>();
            for (int i = 0; i < brutos.size(); i++) gravados.add(brutos.get(i).subtract(descuentos.get(i)));
            BigDecimal totalGravado = gravados.stream().reduce(CERO, BigDecimal::add);
            List<BigDecimal> ivas = repartirConResto(dos(totalGravado.multiply(tasa)), gravados, tasa);
            for (int i = 0; i < brutos.size(); i++) {
                lineas.add(new Linea(brutos.get(i), descuentos.get(i), gravados.get(i), ivas.get(i)));
            }
        }
        BigDecimal subtotal = lineas.stream().map(Linea::subtotalSinIva).reduce(CERO, BigDecimal::add);
        BigDecimal iva = lineas.stream().map(Linea::iva).reduce(CERO, BigDecimal::add);
        BigDecimal descuento = descuentos.stream().reduce(CERO, BigDecimal::add);
        return new Resultado(List.copyOf(lineas), subtotal, iva, descuento, subtotal.add(iva));
    }

    private static BigDecimal tasa(BigDecimal ivaPct) {
        return ivaPct.divide(CIEN, 10, RoundingMode.HALF_UP);
    }

    private static List<BigDecimal> repartir(BigDecimal monto, List<BigDecimal> pesos) {
        BigDecimal totalPesos = pesos.stream().reduce(CERO, BigDecimal::add);
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal asignado = CERO;
        for (int i = 0; i < pesos.size(); i++) {
            BigDecimal parte;
            if (i == pesos.size() - 1) {
                parte = monto.subtract(asignado);
            } else if (totalPesos.signum() == 0) {
                parte = CERO;
            } else {
                parte = dos(monto.multiply(pesos.get(i)).divide(totalPesos, 10, RoundingMode.HALF_UP));
            }
            partes.add(parte);
            asignado = asignado.add(parte);
        }
        return partes;
    }

    private static List<BigDecimal> repartirConResto(BigDecimal total, List<BigDecimal> bases, BigDecimal tasa) {
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal asignado = CERO;
        for (int i = 0; i < bases.size(); i++) {
            BigDecimal parte = i == bases.size() - 1 ? total.subtract(asignado) : dos(bases.get(i).multiply(tasa));
            partes.add(parte);
            asignado = asignado.add(parte);
        }
        return partes;
    }

    private static BigDecimal dos(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}

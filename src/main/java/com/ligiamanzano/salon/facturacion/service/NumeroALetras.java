package com.ligiamanzano.salon.facturacion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class NumeroALetras {

    private static final String[] UNIDADES = {"", "UNO", "DOS", "TRES", "CUATRO", "CINCO", "SEIS", "SIETE", "OCHO", "NUEVE",
            "DIEZ", "ONCE", "DOCE", "TRECE", "CATORCE", "QUINCE", "DIECISÉIS", "DIECISIETE", "DIECIOCHO", "DIECINUEVE",
            "VEINTE", "VEINTIUNO", "VEINTIDÓS", "VEINTITRÉS", "VEINTICUATRO", "VEINTICINCO", "VEINTISÉIS", "VEINTISIETE",
            "VEINTIOCHO", "VEINTINUEVE"};
    private static final String[] DECENAS = {"", "", "", "TREINTA", "CUARENTA", "CINCUENTA", "SESENTA", "SETENTA", "OCHENTA", "NOVENTA"};
    private static final String[] CENTENAS = {"", "CIENTO", "DOSCIENTOS", "TRESCIENTOS", "CUATROCIENTOS", "QUINIENTOS",
            "SEISCIENTOS", "SETECIENTOS", "OCHOCIENTOS", "NOVECIENTOS"};

    private NumeroALetras() {}

    public static String dolares(BigDecimal monto) {
        BigDecimal valor = monto.setScale(2, RoundingMode.HALF_UP);
        long entero = valor.longValue();
        int centavos = valor.subtract(BigDecimal.valueOf(entero)).movePointRight(2).intValue();
        return (entero == 0 ? "CERO" : letras(entero)) + " " + String.format("%02d", centavos) + "/100 USD";
    }

    private static String letras(long n) {
        if (n >= 1_000_000) {
            long millones = n / 1_000_000;
            String parte = millones == 1 ? "UN MILLÓN" : apocopar(letras(millones)) + " MILLONES";
            return n % 1_000_000 == 0 ? parte : parte + " " + letras(n % 1_000_000);
        }
        if (n >= 1000) {
            long miles = n / 1000;
            String parte = miles == 1 ? "MIL" : apocopar(letras(miles)) + " MIL";
            return n % 1000 == 0 ? parte : parte + " " + letras(n % 1000);
        }
        if (n == 100) return "CIEN";
        if (n > 100) return CENTENAS[(int) (n / 100)] + (n % 100 == 0 ? "" : " " + letras(n % 100));
        if (n < 30) return UNIDADES[(int) n];
        return DECENAS[(int) (n / 10)] + (n % 10 == 0 ? "" : " Y " + UNIDADES[(int) (n % 10)]);
    }

    private static String apocopar(String texto) {
        if (texto.endsWith("VEINTIUNO")) return texto.substring(0, texto.length() - 3) + "ÚN";
        if (texto.endsWith("UNO")) return texto.substring(0, texto.length() - 1);
        return texto;
    }
}

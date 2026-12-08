package com.ligiamanzano.salon.common.util;

public final class Documentos {

    public static final String DUI_INVALIDO = "Ese DUI no existe: revisa el último dígito.";
    public static final String NIT_INVALIDO = "Ese NIT de 9 dígitos (DUI homologado) no existe: revisa el último dígito.";
    public static final String TIPO_DUI = "13";
    public static final String TIPO_NIT = "36";

    private Documentos() {
    }

    public static boolean duiValido(String dui) {
        if (dui == null || !dui.matches("\\d{8}-\\d")) return false;
        int suma = 0;
        for (int i = 0; i < 8; i++) suma += (dui.charAt(i) - '0') * (9 - i);
        return (10 - suma % 10) % 10 == dui.charAt(9) - '0';
    }

    public static boolean nitHomologadoValido(String nit) {
        return nit == null || nit.length() != 9 || duiValido(nit.substring(0, 8) + "-" + nit.charAt(8));
    }

    public static String tipoParaHacienda(String tipo) {
        return TIPO_DUI.equals(tipo) ? TIPO_NIT : tipo;
    }

    public static String numeroParaHacienda(String tipo, String numero) {
        return TIPO_DUI.equals(tipo) && numero != null ? numero.replace("-", "") : numero;
    }
}

package com.ligiamanzano.salon.facturacion.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class DiasHabiles {

    private static final List<MonthDay> ASUETOS_FIJOS = List.of(
            MonthDay.of(1, 1),
            MonthDay.of(5, 1),
            MonthDay.of(5, 10),
            MonthDay.of(6, 17),
            MonthDay.of(8, 6),
            MonthDay.of(9, 15),
            MonthDay.of(11, 2),
            MonthDay.of(12, 25));
    private static final int DIA_HABIL_DEL_PLAZO = 10;

    private DiasHabiles() {}

    public static Set<LocalDate> asuetos(int anio) {
        Set<LocalDate> dias = new HashSet<>();
        for (MonthDay d : ASUETOS_FIJOS) dias.add(d.atYear(anio));
        LocalDate pascua = domingoDePascua(anio);
        dias.add(pascua.minusDays(3));
        dias.add(pascua.minusDays(2));
        dias.add(pascua.minusDays(1));
        return dias;
    }

    public static boolean esHabil(LocalDate fecha) {
        DayOfWeek dia = fecha.getDayOfWeek();
        return dia != DayOfWeek.SATURDAY && dia != DayOfWeek.SUNDAY && !asuetos(fecha.getYear()).contains(fecha);
    }

    public static LocalDate decimoHabilDelMesSiguiente(LocalDate fecha) {
        LocalDate dia = fecha.withDayOfMonth(1).plusMonths(1);
        int habiles = 0;
        while (true) {
            if (esHabil(dia) && ++habiles == DIA_HABIL_DEL_PLAZO) return dia;
            dia = dia.plusDays(1);
        }
    }

    public static LocalDate domingoDePascua(int anio) {
        int a = anio % 19;
        int b = anio / 100;
        int c = anio % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mes = (h + l - 7 * m + 114) / 31;
        int dia = (h + l - 7 * m + 114) % 31 + 1;
        return LocalDate.of(anio, mes, dia);
    }
}

package com.ligiamanzano.salon.planilla.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public final class CalculoDescuentosLey {

    public static final int DIAS_QUINCENA = 15;
    public static final BigDecimal AGUINALDO_EXENTO = new BigDecimal("817.60");
    public static final BigDecimal TOPE_QUINCENA_25 = new BigDecimal("1500");

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal TREINTA = BigDecimal.valueOf(30);
    private static final BigDecimal DOS = BigDecimal.valueOf(2);
    private static final BigDecimal DIAS_ANIO = BigDecimal.valueOf(365);
    private static final BigDecimal QUINCE = BigDecimal.valueOf(15);
    private static final BigDecimal RECARGO_VACACION = new BigDecimal("0.30");
    private static final BigDecimal MEDIO = new BigDecimal("0.5");

    private static final BigDecimal[][] TRAMOS_RENTA = {
            {new BigDecimal("275.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO},
            {new BigDecimal("447.62"), new BigDecimal("8.83"), BigDecimal.valueOf(10), new BigDecimal("275.00")},
            {new BigDecimal("1019.05"), new BigDecimal("30.00"), BigDecimal.valueOf(20), new BigDecimal("447.62")},
            {null, new BigDecimal("144.28"), BigDecimal.valueOf(30), new BigDecimal("1019.05")}
    };

    private CalculoDescuentosLey() {}

    public record Reglas(BigDecimal isssEmpleadoPct, BigDecimal isssTopeMensual, BigDecimal afpEmpleadoPct) {}

    public record Empleado(BigDecimal sueldoBaseMensual, LocalDate fechaIngreso, LocalDate fechaBaja,
                           String afpAdministradora, String numeroIsss) {

        public boolean cotizaIsss() {
            return numeroIsss != null && !numeroIsss.isBlank();
        }

        public boolean cotizaAfp() {
            return afpAdministradora != null && !afpAdministradora.isBlank();
        }
    }

    public record Ajuste(Integer diasTrabajados, boolean conVacacion, BigDecimal otrosDescuentos, BigDecimal renta, String motivo) {}

    public record Linea(int diasSistema, int diasTrabajados, BigDecimal salario, BigDecimal vacacion, BigDecimal comisiones,
                        BigDecimal devengado, BigDecimal isss, BigDecimal afp, BigDecimal renta, BigDecimal rentaSistema,
                        boolean rentaManual, BigDecimal otrosDescuentos, BigDecimal liquido) {}

    public record Prestacion(LocalDate periodoDesde, LocalDate periodoHasta, int diasComputados, BigDecimal factor,
                             boolean completo, BigDecimal monto) {}

    public static LocalDate finDeQuincena(LocalDate inicio) {
        return inicio.getDayOfMonth() == 1 ? inicio.plusDays(14) : inicio.withDayOfMonth(inicio.lengthOfMonth());
    }

    public static LocalDate inicioDeQuincena(LocalDate fecha) {
        return fecha.getDayOfMonth() <= DIAS_QUINCENA ? fecha.withDayOfMonth(1) : fecha.withDayOfMonth(16);
    }

    public static int diasTrabajados(LocalDate fechaIngreso, LocalDate fechaBaja, LocalDate inicio, LocalDate fin) {
        if (fechaIngreso.isAfter(fin) || (fechaBaja != null && fechaBaja.isBefore(inicio))) return 0;
        //La quincena siempre vale 15 días aunque el mes tenga 28 o 31; se restan los días antes del ingreso y después de la baja
        int antes = fechaIngreso.isAfter(inicio) ? posicion(fechaIngreso, inicio) - 1 : 0;
        int despues = fechaBaja != null && fechaBaja.isBefore(fin) ? DIAS_QUINCENA - posicion(fechaBaja, inicio) : 0;
        return Math.max(0, DIAS_QUINCENA - antes - despues);
    }

    private static int posicion(LocalDate fecha, LocalDate inicio) {
        return Math.min(fecha.getDayOfMonth() - inicio.getDayOfMonth() + 1, DIAS_QUINCENA);
    }

    public static BigDecimal rentaQuincenal(BigDecimal gravado) {
        //Cada tramo es: hasta cuánto aplica, la cuota fija, el porcentaje y desde dónde se cuenta el exceso
        for (BigDecimal[] tramo : TRAMOS_RENTA) {
            if (tramo[0] == null || gravado.compareTo(tramo[0]) <= 0) {
                BigDecimal exceso = gravado.subtract(tramo[3]).max(BigDecimal.ZERO);
                return centavos(tramo[1].add(exceso.multiply(tramo[2]).divide(CIEN)));
            }
        }
        throw new IllegalStateException();
    }

    public static BigDecimal recargoVacacion(BigDecimal sueldoBaseMensual) {
        return centavos(sueldoBaseMensual.divide(DOS).multiply(RECARGO_VACACION));
    }

    public static Linea linea(Empleado e, BigDecimal comisiones, Ajuste ajuste, LocalDate inicio, LocalDate fin, Reglas reglas) {
        int diasSistema = diasTrabajados(e.fechaIngreso(), e.fechaBaja(), inicio, fin);
        int dias = ajuste != null && ajuste.diasTrabajados() != null ? ajuste.diasTrabajados() : diasSistema;
        BigDecimal salario = centavos(e.sueldoBaseMensual().multiply(BigDecimal.valueOf(dias)).divide(TREINTA, 10, RoundingMode.HALF_UP));
        BigDecimal vacacion = ajuste != null && ajuste.conVacacion() ? recargoVacacion(e.sueldoBaseMensual()) : centavos(BigDecimal.ZERO);
        BigDecimal devengado = centavos(salario.add(vacacion).add(comisiones));
        BigDecimal cotiza = devengado.max(BigDecimal.ZERO);
        //El ISSS se cobra hasta la mitad del tope mensual por ser quincena; la AFP no tiene tope. La renta se saca de lo que queda
        BigDecimal isss = e.cotizaIsss()
                ? centavos(cotiza.min(reglas.isssTopeMensual().divide(DOS)).multiply(reglas.isssEmpleadoPct()).divide(CIEN))
                : centavos(BigDecimal.ZERO);
        BigDecimal afp = e.cotizaAfp() ? centavos(cotiza.multiply(reglas.afpEmpleadoPct()).divide(CIEN)) : centavos(BigDecimal.ZERO);
        BigDecimal rentaSistema = rentaQuincenal(cotiza.subtract(isss).subtract(afp));
        boolean rentaManual = ajuste != null && ajuste.renta() != null;
        BigDecimal renta = rentaManual ? centavos(ajuste.renta()) : rentaSistema;
        BigDecimal otros = centavos(ajuste == null || ajuste.otrosDescuentos() == null ? BigDecimal.ZERO : ajuste.otrosDescuentos());
        BigDecimal liquido = devengado.subtract(isss).subtract(afp).subtract(renta).subtract(otros);
        return new Linea(diasSistema, dias, salario, vacacion, centavos(comisiones), devengado, isss, afp, renta, rentaSistema,
                rentaManual, otros, liquido);
    }

    public static Prestacion aguinaldo(LocalDate fechaIngreso, BigDecimal sueldoBaseMensual, int anio) {
        LocalDate corte = LocalDate.of(anio, 12, 12);
        LocalDate unAnio = LocalDate.of(anio - 1, 12, 12);
        LocalDate desde = fechaIngreso.isAfter(unAnio) ? fechaIngreso : unAnio;
        int dias = (int) ChronoUnit.DAYS.between(desde, corte);
        if (dias <= 0) return null;
        boolean completo = cumplio(fechaIngreso, 1, corte);
        //Menos de un año: proporcional a los días. De 1 a 3 años 15 días de salario, de 3 a 10 años 19 y de 10 en adelante 21
        BigDecimal factor = !completo ? centavos(BigDecimal.valueOf(dias).multiply(QUINCE).divide(DIAS_ANIO, 10, RoundingMode.HALF_UP))
                : cumplio(fechaIngreso, 10, corte) ? BigDecimal.valueOf(21)
                : cumplio(fechaIngreso, 3, corte) ? BigDecimal.valueOf(19)
                : BigDecimal.valueOf(15);
        BigDecimal monto = centavos(sueldoBaseMensual.multiply(factor).divide(TREINTA, 10, RoundingMode.HALF_UP));
        return new Prestacion(desde, corte, dias, factor, completo, monto);
    }

    public static Prestacion quincena25(LocalDate fechaIngreso, BigDecimal sueldoBaseMensual, int anio) {
        LocalDate desde = LocalDate.of(anio - 1, 1, 15);
        LocalDate hasta = LocalDate.of(anio, 1, 14);
        if (fechaIngreso.isAfter(hasta) || sueldoBaseMensual.compareTo(TOPE_QUINCENA_25) > 0) return null;
        boolean completo = !fechaIngreso.isAfter(desde);
        LocalDate inicio = completo ? desde : fechaIngreso;
        int dias = (int) ChronoUnit.DAYS.between(inicio, hasta) + 1;
        BigDecimal mitad = sueldoBaseMensual.divide(DOS);
        BigDecimal monto = completo ? centavos(mitad)
                : centavos(mitad.multiply(BigDecimal.valueOf(dias)).divide(DIAS_ANIO, 10, RoundingMode.HALF_UP));
        return new Prestacion(inicio, hasta, dias, MEDIO, completo, monto);
    }

    private static boolean cumplio(LocalDate ingreso, int anios, LocalDate fecha) {
        String aniversario = (ingreso.getYear() + anios) + ingreso.toString().substring(4);
        return aniversario.compareTo(fecha.toString()) <= 0;
    }

    public static BigDecimal centavos(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.HALF_UP);
    }
}

package com.ligiamanzano.salon.planilla.service;

import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Ajuste;
import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Empleado;
import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Linea;
import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Prestacion;
import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Reglas;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CalculoDescuentosLeyTest {

    static final Reglas REGLAS = new Reglas(new BigDecimal("3"), new BigDecimal("1000"), new BigDecimal("7.25"));
    static final LocalDate INICIO = LocalDate.of(2026, 12, 1);
    static final LocalDate FIN = LocalDate.of(2026, 12, 15);

    static Empleado empleado(String sueldo) {
        return new Empleado(new BigDecimal(sueldo), LocalDate.of(2020, 1, 6), null, "CRECER", "123456789");
    }

    @ParameterizedTest
    @CsvSource({
            "408.80, false, 0,      0,     204.40, 6.13,  14.82, 0.00,  183.45",
            "600.00, false, 0,      15.00, 300.00, 9.00,  21.75, 0.00,  254.25",
            "600.00, true,  40.00,  0,     430.00, 12.90, 31.18, 19.92, 366.00",
            "600.00, false, 250.00, 0,     550.00, 15.00, 39.88, 39.50, 455.62",
            "500.00, false, 90.00,  0,     340.00, 10.20, 24.65, 11.85, 293.30"
    })
    void losCasosDelContrato(String sueldo, boolean vacacion, String comisiones, String otros, String devengado,
                             String isss, String afp, String renta, String liquido) {
        Ajuste ajuste = new Ajuste(null, vacacion, new BigDecimal(otros), null, "prueba");
        Linea l = CalculoDescuentosLey.linea(empleado(sueldo), new BigDecimal(comisiones), ajuste, INICIO, FIN, REGLAS);
        assertEquals(new BigDecimal(devengado), l.devengado());
        assertEquals(new BigDecimal(isss), l.isss());
        assertEquals(new BigDecimal(afp), l.afp());
        assertEquals(new BigDecimal(renta), l.renta());
        assertEquals(new BigDecimal(liquido), l.liquido());
    }

    @Test
    void sinIsssNiAfpNoSeDescuentan() {
        Empleado e = new Empleado(new BigDecimal("600.00"), LocalDate.of(2020, 1, 6), null, null, " ");
        Linea l = CalculoDescuentosLey.linea(e, BigDecimal.ZERO, null, INICIO, FIN, REGLAS);
        assertEquals(new BigDecimal("0.00"), l.isss());
        assertEquals(new BigDecimal("0.00"), l.afp());
        assertEquals(new BigDecimal("11.33"), l.renta());
    }

    @Test
    void elAjusteCambiaDiasYRenta() {
        Linea l = CalculoDescuentosLey.linea(empleado("600.00"), BigDecimal.ZERO, new Ajuste(10, false, BigDecimal.ZERO, new BigDecimal("5"), "x"),
                INICIO, FIN, REGLAS);
        assertEquals(15, l.diasSistema());
        assertEquals(10, l.diasTrabajados());
        assertEquals(new BigDecimal("200.00"), l.salario());
        assertEquals(new BigDecimal("5.00"), l.renta());
        assertEquals(new BigDecimal("0.00"), l.rentaSistema());
        assertEquals(true, l.rentaManual());
    }

    @ParameterizedTest
    @CsvSource({
            "2020-01-01, ,           2026-12-01, 15",
            "2026-12-04, ,           2026-12-01, 12",
            "2026-12-20, ,           2026-12-16, 11",
            "2020-01-01, 2026-12-20, 2026-12-16, 5",
            "2020-01-01, 2026-12-31, 2026-12-16, 15",
            "2020-01-01, 2026-12-30, 2026-12-16, 15",
            "2020-01-01, 2026-12-29, 2026-12-16, 14",
            "2020-01-01, 2027-02-20, 2027-02-16, 5",
            "2027-01-01, ,           2026-12-16, 0",
            "2020-01-01, 2026-11-30, 2026-12-01, 0"
    })
    void dias(LocalDate ingreso, LocalDate baja, LocalDate inicio, int dias) {
        assertEquals(dias, CalculoDescuentosLey.diasTrabajados(ingreso, baja, inicio, CalculoDescuentosLey.finDeQuincena(inicio)));
    }

    @ParameterizedTest
    @CsvSource({"275.00, 0.00", "275.01, 8.83", "305.15, 11.85", "447.62, 26.09", "447.63, 30.00", "1019.06, 144.28", "1100.00, 168.57"})
    void renta(String gravado, String renta) {
        assertEquals(new BigDecimal(renta), CalculoDescuentosLey.rentaQuincenal(new BigDecimal(gravado)));
    }

    @Test
    void aguinaldoYQuincena25() {
        BigDecimal sueldo = new BigDecimal("408.80");
        Prestacion tres = CalculoDescuentosLey.aguinaldo(LocalDate.of(2023, 3, 6), sueldo, 2026);
        assertEquals(new BigDecimal("258.91"), tres.monto());
        assertEquals(365, tres.diasComputados());
        assertEquals(new BigDecimal("15"), CalculoDescuentosLey.aguinaldo(LocalDate.of(2024, 12, 12), sueldo, 2026).factor());
        assertEquals(new BigDecimal("204.40"), CalculoDescuentosLey.aguinaldo(LocalDate.of(2024, 12, 12), sueldo, 2026).monto());
        assertEquals(new BigDecimal("21"), CalculoDescuentosLey.aguinaldo(LocalDate.of(2016, 12, 12), sueldo, 2026).factor());
        Prestacion nueva = CalculoDescuentosLey.aguinaldo(LocalDate.of(2026, 2, 3), sueldo, 2026);
        assertEquals(312, nueva.diasComputados());
        assertEquals(new BigDecimal("12.82"), nueva.factor());
        assertEquals(new BigDecimal("174.69"), nueva.monto());
        assertNull(CalculoDescuentosLey.aguinaldo(LocalDate.of(2026, 12, 12), sueldo, 2026));

        Prestacion q25 = CalculoDescuentosLey.quincena25(LocalDate.of(2026, 2, 3), sueldo, 2027);
        assertEquals(346, q25.diasComputados());
        assertEquals(new BigDecimal("193.76"), q25.monto());
        assertEquals(new BigDecimal("204.40"), CalculoDescuentosLey.quincena25(LocalDate.of(2020, 1, 6), sueldo, 2027).monto());
        assertEquals(365, CalculoDescuentosLey.quincena25(LocalDate.of(2020, 1, 6), sueldo, 2027).diasComputados());
        assertNull(CalculoDescuentosLey.quincena25(LocalDate.of(2020, 1, 6), new BigDecimal("1500.01"), 2027));
    }
}

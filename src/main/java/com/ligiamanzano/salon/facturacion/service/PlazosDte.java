package com.ligiamanzano.salon.facturacion.service;

import java.time.LocalDate;

public final class PlazosDte {

    private static final String FACTURA = "01";
    private static final int MESES_FACTURA = 3;
    private static final int MESES_NOTA_CREDITO = 3;

    private PlazosDte() {}

    public static LocalDate anulacion(String tipoDte, LocalDate fechaSello) {
        return FACTURA.equals(tipoDte) ? fechaSello.plusMonths(MESES_FACTURA) : DiasHabiles.decimoHabilDelMesSiguiente(fechaSello);
    }

    public static LocalDate notaCredito(LocalDate fecEmiCredito) {
        return fecEmiCredito.plusMonths(MESES_NOTA_CREDITO);
    }
}

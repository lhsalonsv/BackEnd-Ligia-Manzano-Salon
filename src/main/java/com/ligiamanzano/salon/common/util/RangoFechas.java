package com.ligiamanzano.salon.common.util;

import com.ligiamanzano.salon.common.exception.OperacionInvalidaException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;

public record RangoFechas(LocalDate desde, LocalDate hasta) {

    public static RangoFechas de(LocalDate fecha, LocalDate desde, LocalDate hasta, long diasMaximos, LocalDate porDefecto) {
        if (desde == null && hasta == null) {
            LocalDate dia = fecha != null ? fecha : porDefecto;
            if (dia == null) throw error("fecha", "Elija la fecha.");
            return new RangoFechas(dia, dia);
        }
        if (desde == null) throw error("desde", "Elija la fecha inicial.");
        if (hasta == null) throw error("hasta", "Elija la fecha final.");
        return entre(desde, hasta, diasMaximos);
    }

    public static RangoFechas entre(LocalDate desde, LocalDate hasta, long diasMaximos) {
        if (hasta.isBefore(desde)) throw error("hasta", "Tiene que ser igual o después de la fecha inicial.");
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 > diasMaximos) {
            throw error("hasta", "El rango no puede pasar de " + diasMaximos + " días.");
        }
        return new RangoFechas(desde, hasta);
    }

    public boolean unDia() {
        return desde.equals(hasta);
    }

    private static OperacionInvalidaException error(String campo, String mensaje) {
        return new OperacionInvalidaException("Revise los campos marcados", "DATOS_INVALIDOS", Map.of(campo, mensaje));
    }
}

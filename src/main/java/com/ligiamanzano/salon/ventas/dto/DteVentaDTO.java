package com.ligiamanzano.salon.ventas.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public record DteVentaDTO(
        Integer idDte,
        String tipoDte,
        String numeroControl,
        String codigoGeneracion,
        String estado,
        String selloRecibido,
        LocalDate fecEmi,
        LocalTime horEmi
) {}

package com.ligiamanzano.salon.facturacion.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record DocumentoDteDTO(
        Integer idDte,
        String tipoDte,
        String numeroControl,
        String codigoGeneracion,
        String estado,
        LocalDate fecEmi,
        @JsonFormat(pattern = "HH:mm:ss") LocalTime horEmi,
        String receptorNombre,
        BigDecimal totalPagar,
        Integer idVenta,
        Integer idDteRelacionado
) {}

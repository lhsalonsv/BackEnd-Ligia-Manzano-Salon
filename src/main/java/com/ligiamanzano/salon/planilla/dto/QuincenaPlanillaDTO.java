package com.ligiamanzano.salon.planilla.dto;

import com.ligiamanzano.salon.configuracion.dto.EmisorEncabezadoDTO;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record QuincenaPlanillaDTO(
        Integer idPlanilla,
        LocalDate inicio,
        LocalDate fin,
        String estado,
        String cerradaPor,
        OffsetDateTime cerradaEn,
        boolean contabilizada,
        boolean reabrible,
        LocalDate porCerrar,
        RevisionPlanillaDTO revision,
        EmisorEncabezadoDTO emisor,
        List<FilaPlanillaDTO> empleados,
        TotalesPlanillaDTO totales
) {}

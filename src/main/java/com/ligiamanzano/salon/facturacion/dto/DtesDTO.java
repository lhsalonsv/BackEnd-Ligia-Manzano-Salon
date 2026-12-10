package com.ligiamanzano.salon.facturacion.dto;

import java.time.LocalDate;
import java.util.List;

public record DtesDTO(
        LocalDate fecha,
        LocalDate desde,
        LocalDate hasta,
        List<DocumentoDteDTO> documentos,
        HaciendaDTO hacienda,
        ContingenciaAbiertaDTO contingencia,
        List<RechazadoDTO> rechazados
) {}

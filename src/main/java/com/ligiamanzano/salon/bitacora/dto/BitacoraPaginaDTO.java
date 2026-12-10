package com.ligiamanzano.salon.bitacora.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record BitacoraPaginaDTO(
        LocalDate desde,
        LocalDate hasta,
        List<BitacoraRegistroDTO> contenido,
        long totalElementos,
        Map<String, Long> conteos,
        List<PersonaBitacoraDTO> personas
) {}

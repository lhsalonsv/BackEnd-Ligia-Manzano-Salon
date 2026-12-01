package com.ligiamanzano.salon.agenda.dto;

import java.util.List;

public record EstilistaDTO(
        Integer idEmpleado,
        String nombre,
        List<Integer> especialidades,
        List<BloqueDTO> bloques
) {}

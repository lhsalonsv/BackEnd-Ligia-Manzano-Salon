package com.ligiamanzano.salon.agenda.dto;

public record ClienteCitaDTO(
        Integer idCliente,
        String nombre,
        String apellido,
        String telefono,
        String alergias
) {}

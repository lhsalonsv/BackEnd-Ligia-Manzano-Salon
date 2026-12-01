package com.ligiamanzano.salon.agenda.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

public record HorarioDiaDTO(
        boolean abierto,
        @JsonFormat(pattern = "HH:mm") LocalTime horaAbre,
        @JsonFormat(pattern = "HH:mm") LocalTime horaCierra
) {}

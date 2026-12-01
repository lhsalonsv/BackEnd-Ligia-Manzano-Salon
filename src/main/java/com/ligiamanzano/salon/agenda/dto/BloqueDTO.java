package com.ligiamanzano.salon.agenda.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalTime;

public record BloqueDTO(
        @JsonFormat(pattern = "HH:mm") LocalTime horaInicio,
        @JsonFormat(pattern = "HH:mm") LocalTime horaFin
) {}

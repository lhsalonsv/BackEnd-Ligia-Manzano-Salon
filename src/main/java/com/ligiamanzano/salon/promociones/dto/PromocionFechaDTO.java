package com.ligiamanzano.salon.promociones.dto;

import java.time.LocalDate;
import java.util.List;

public record PromocionFechaDTO(Integer idFecha, LocalDate desde, LocalDate hasta, List<Integer> dias) {}

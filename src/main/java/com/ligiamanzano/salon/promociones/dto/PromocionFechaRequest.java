package com.ligiamanzano.salon.promociones.dto;

import java.time.LocalDate;
import java.util.List;

public record PromocionFechaRequest(LocalDate desde, LocalDate hasta, List<Integer> dias) {}

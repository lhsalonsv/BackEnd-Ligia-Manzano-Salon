package com.ligiamanzano.salon.caja.dto;

import java.util.List;

public record CajaActualDTO(CajaDTO caja, List<CajaDTO> porContar) {}

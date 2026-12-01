package com.ligiamanzano.salon.facturacion.dto;

import java.time.OffsetDateTime;

public record HaciendaDTO(Boolean enLinea, OffsetDateTime ultimoIntento, OffsetDateTime proximoIntento) {}

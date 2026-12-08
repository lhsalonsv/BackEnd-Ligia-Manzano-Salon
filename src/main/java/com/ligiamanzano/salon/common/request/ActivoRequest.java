package com.ligiamanzano.salon.common.request;

import jakarta.validation.constraints.NotNull;

public record ActivoRequest(@NotNull(message = "Diga si está activo") Boolean activo) {}

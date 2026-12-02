package com.ligiamanzano.salon.facturacion.service;

import com.ligiamanzano.salon.common.exception.ConflictoException;

import java.util.List;
import java.util.Map;

public class RechazoHaciendaException extends ConflictoException {

    public RechazoHaciendaException(String mensaje, List<String> observaciones) {
        super(mensaje, "RECHAZADO_MH", null, Map.of("observaciones", observaciones == null ? List.of() : observaciones));
    }
}

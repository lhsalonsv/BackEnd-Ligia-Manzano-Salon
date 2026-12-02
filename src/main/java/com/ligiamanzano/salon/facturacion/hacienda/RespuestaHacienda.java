package com.ligiamanzano.salon.facturacion.hacienda;

import java.time.OffsetDateTime;
import java.util.List;

public record RespuestaHacienda(Integer httpStatus, String estado, String selloRecibido, OffsetDateTime fhProcesamiento,
                                String clasificaMsg, String codigoMsg, String descripcionMsg, List<String> observaciones) {

    public static final String PROCESADO = "PROCESADO";
    public static final String RECHAZADO = "RECHAZADO";

    public boolean procesado() {
        return PROCESADO.equals(estado);
    }
}

package com.ligiamanzano.salon.common.exception;

public class ServicioNoDisponibleException extends RuntimeException {

    private final String codigo;

    public ServicioNoDisponibleException(String mensaje, String codigo) {
        super(mensaje);
        this.codigo = codigo;
    }

    public String getCodigo() { return codigo; }
}

package com.ligiamanzano.salon.facturacion.dto;

public record ReenvioRequest(Receptor receptor) {

    public record Receptor(String nombre, String tipoDocumento, String numDocumento, String correo) {}
}

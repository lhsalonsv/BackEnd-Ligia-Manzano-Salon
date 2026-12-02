package com.ligiamanzano.salon.facturacion.hacienda;

import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class HaciendaClient {

    public boolean conectado() {
        return false;
    }

    public Optional<RespuestaHacienda> recibirDte(String ambiente, String tipoDte, int version, String codigoGeneracion, String json) {
        return Optional.empty();
    }

    public Optional<RespuestaHacienda> anular(String ambiente, String evento) {
        return Optional.empty();
    }
}

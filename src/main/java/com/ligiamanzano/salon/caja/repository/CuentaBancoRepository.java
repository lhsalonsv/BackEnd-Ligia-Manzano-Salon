package com.ligiamanzano.salon.caja.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class CuentaBancoRepository {

    public static final String CUENTAS_CORRIENTES = "11010301";

    private final JdbcClient jdbc;

    public record Cuenta(String codigo, String nombre) {}

    public List<Cuenta> activas() {
        return jdbc.sql("""
                        select codigo, nombre
                          from tb_cuentas_contables
                         where codigo_padre = :padre and activa and acepta_movimiento
                         order by codigo
                        """)
                .param("padre", CUENTAS_CORRIENTES)
                .query(Cuenta.class).list();
    }
}

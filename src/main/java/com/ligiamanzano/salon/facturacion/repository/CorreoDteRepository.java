package com.ligiamanzano.salon.facturacion.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class CorreoDteRepository {

    private final JdbcClient jdbc;

    public OffsetDateTime marcarEnviado(int idDte) {
        return jdbc.sql("update tb_dtes set correo_enviado_en = now() where id_dte = :id returning correo_enviado_en")
                .param("id", idDte).query(OffsetDateTime.class).single();
    }

    public Map<Short, String> unidades() {
        Map<Short, String> m = new HashMap<>();
        jdbc.sql("select cod_unidad_medida, nombre from tb_cat_unidades_medida")
                .query(rs -> { m.put(rs.getShort("cod_unidad_medida"), rs.getString("nombre")); });
        return m;
    }
}

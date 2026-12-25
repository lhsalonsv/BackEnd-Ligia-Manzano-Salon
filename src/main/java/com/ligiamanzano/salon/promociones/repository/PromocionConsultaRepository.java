package com.ligiamanzano.salon.promociones.repository;

import com.ligiamanzano.salon.promociones.entity.PromocionEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class PromocionConsultaRepository {

    public record Articulo(int id, String nombre) {}

    private final JdbcClient jdbc;

    public List<Articulo> articulos(String alcance, Collection<Integer> ids) {
        String sql = switch (alcance) {
            case PromocionEntity.PRODUCTO -> "select id_producto as id, nombre_producto as nombre from tb_productos where id_producto in (:ids)";
            case PromocionEntity.MARCA -> "select id_marca as id, nombre_marca as nombre from tb_marcas where id_marca in (:ids)";
            case PromocionEntity.SERVICIO -> "select id_servicio as id, nombre_servicio as nombre from tb_servicios where id_servicio in (:ids)";
            default -> "select id_especialidad as id, nombre_especialidad as nombre from tb_especialidades where id_especialidad in (:ids)";
        };
        return jdbc.sql(sql + " order by nombre, id")
                .param("ids", ids)
                .query((rs, n) -> new Articulo(rs.getInt("id"), rs.getString("nombre")))
                .list();
    }
}

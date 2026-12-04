package com.ligiamanzano.salon.common.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class CodigoRepository {

    public static final String SERIE_PRODUCTOS = "V";

    private final JdbcClient jdbc;

    public String siguiente(String letra) {
        return jdbc.sql("select fn_siguiente_codigo(cast(:letra as char(1)))")
                .param("letra", letra)
                .query(String.class)
                .single();
    }

    public void bloquearSerie(String codigo) {
        char inicial = codigo.charAt(0);
        if (inicial < 'A' || inicial > 'Z') return;
        jdbc.sql("select 1 from pg_advisory_xact_lock(hashtext(:llave))")
                .param("llave", "serie-codigo-" + inicial)
                .query(Integer.class)
                .single();
    }

    public Optional<String> productoConCodigo(String codigo, Integer excluir) {
        return jdbc.sql("""
                        select nombre_producto from tb_productos
                         where upper(codigo) = upper(:codigo)
                           and (cast(:excluir as integer) is null or id_producto <> cast(:excluir as integer))
                         limit 1
                        """)
                .param("codigo", codigo)
                .param("excluir", excluir)
                .query(String.class)
                .optional();
    }

    public Optional<String> servicioConCodigo(String codigo, Integer excluir) {
        return jdbc.sql("""
                        select nombre_servicio from tb_servicios
                         where upper(codigo) = upper(:codigo)
                           and (cast(:excluir as integer) is null or id_servicio <> cast(:excluir as integer))
                         limit 1
                        """)
                .param("codigo", codigo)
                .param("excluir", excluir)
                .query(String.class)
                .optional();
    }

    public boolean productoVendido(int idProducto) {
        return jdbc.sql("select exists (select 1 from tb_detalle_ventas where id_producto = :id)")
                .param("id", idProducto)
                .query(Boolean.class)
                .single();
    }
}

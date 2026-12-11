package com.ligiamanzano.salon.facturacion.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ReenvioRepository {

    public record ParaReenviar(int idDte, String tipoDte, String estado, String numeroControl, Integer idCliente, String json) {}

    private final JdbcClient jdbc;

    public Optional<ParaReenviar> bloquear(int idDte) {
        return jdbc.sql("""
                        select id_dte, tipo_dte, estado, numero_control, id_cliente, json_dte::text as json
                          from tb_dtes where id_dte = :id
                           for update
                        """)
                .param("id", idDte)
                .query((rs, n) -> new ParaReenviar(rs.getInt("id_dte"), rs.getString("tipo_dte"), rs.getString("estado"),
                        rs.getString("numero_control"), rs.getObject("id_cliente", Integer.class), rs.getString("json")))
                .optional();
    }

    public void corregir(int idDte, String json, String tipoDocumento, String numDocumento, String nrc, String nombre, String correo) {
        jdbc.sql("""
                update tb_dtes set estado = 'PENDIENTE', json_dte = cast(:json as jsonb), receptor_tipo_documento = :tipo,
                                   receptor_num_documento = :numero, receptor_nrc = coalesce(:nrc, receptor_nrc),
                                   receptor_nombre = :nombre, receptor_correo = :correo
                 where id_dte = :id
                """)
                .param("json", json).param("tipo", tipoDocumento).param("numero", numDocumento).param("nrc", nrc)
                .param("nombre", nombre).param("correo", correo).param("id", idDte).update();
    }

    public void cambiarJson(int idDte, String json) {
        jdbc.sql("update tb_dtes set json_dte = cast(:json as jsonb) where id_dte = :id").param("json", json).param("id", idDte).update();
    }

    public void volverAPendiente(int idDte) {
        jdbc.sql("update tb_dtes set estado = 'PENDIENTE' where id_dte = :id").param("id", idDte).update();
    }
}

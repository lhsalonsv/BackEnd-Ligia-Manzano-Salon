package com.ligiamanzano.salon.facturacion.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TransmisionRepository {

    public static final int REINTENTOS_MAXIMOS = 12;

    public record Pendiente(int idDte, String tipoDte, int version, String ambiente, String codigoGeneracion,
                            String numeroControl, String json) {}

    private final JdbcClient jdbc;

    public Optional<Pendiente> bloquearPendiente(int idDte) {
        return jdbc.sql("""
                        select id_dte, tipo_dte, version, ambiente, upper(codigo_generacion::text) as codigo, numero_control,
                               json_dte::text as json
                          from tb_dtes
                         where id_dte = :id and estado = 'PENDIENTE'
                           for update skip locked
                        """)
                .param("id", idDte)
                .query((rs, n) -> new Pendiente(rs.getInt("id_dte"), rs.getString("tipo_dte"), rs.getInt("version"),
                        rs.getString("ambiente").trim(), rs.getString("codigo"), rs.getString("numero_control"), rs.getString("json")))
                .optional();
    }

    public void registrarSinRespuesta(int idDte, String error) {
        jdbc.sql("""
                insert into tb_dtes_transmisiones (id_dte, intento, servicio, error)
                values (:dte, (select coalesce(max(intento), 0) + 1 from tb_dtes_transmisiones where id_dte = :dte),
                        'RECEPCION', :error)
                """)
                .param("dte", idDte).param("error", error)
                .update();
    }

    public boolean yaSeIntento(int idDte) {
        return jdbc.sql("select exists (select 1 from tb_dtes_transmisiones where id_dte = :dte)")
                .param("dte", idDte).query(Boolean.class).single();
    }

    public List<Integer> porReintentar() {
        return jdbc.sql("""
                        select d.id_dte
                          from tb_dtes d
                          join lateral (select count(*) as intentos, max(t.enviado_en) as ultimo,
                                               bool_and(t.http_status is null) as sin_respuesta
                                          from tb_dtes_transmisiones t
                                         where t.id_dte = d.id_dte) t on true
                         where d.estado = 'PENDIENTE'
                           and t.intentos between 1 and :maximo
                           and t.sin_respuesta
                           and t.ultimo < now() - interval '4 minutes'
                           and t.ultimo > now() - interval '24 hours'
                         order by d.id_dte
                         limit 50
                        """)
                .param("maximo", REINTENTOS_MAXIMOS)
                .query(Integer.class)
                .list();
    }
}

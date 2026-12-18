package com.ligiamanzano.salon.facturacion.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CorrelativoService {

    private final JdbcClient jdbc;

    @Transactional
    public long siguiente(int idEmisor, String codEstable, int anio) {
        jdbc.sql("""
                        insert into tb_correlativos_dte (id_emisor, cod_estable, anio)
                        values (:e, :c, cast(:a as smallint))
                        on conflict (id_emisor, cod_estable, anio) do nothing
                        """)
                .param("e", idEmisor).param("c", codEstable).param("a", anio)
                .update();
        //El update suma y devuelve el número en un solo paso, así dos ventas al mismo tiempo nunca reciben el mismo
        return jdbc.sql("""
                        update tb_correlativos_dte
                           set ultimo_numero = ultimo_numero + 1
                         where id_emisor = :e and cod_estable = :c and anio = cast(:a as smallint)
                        returning ultimo_numero
                        """)
                .param("e", idEmisor).param("c", codEstable).param("a", anio)
                .query(Long.class)
                .single();
    }
}

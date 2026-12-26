package com.ligiamanzano.salon.caja.repository;

import com.ligiamanzano.salon.caja.dto.CajaDTO;
import com.ligiamanzano.salon.caja.dto.MontoFormaPagoDTO;
import com.ligiamanzano.salon.common.util.Fechas;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class CajaConsultaRepository {

    private final JdbcClient jdbc;

    public CajaDTO resumen(int idCaja) {
        List<MontoFormaPagoDTO> porForma = jdbc.sql("""
                        select f.id_forma_pago, f.nombre, sum(p.monto) as monto
                          from tb_pagos p
                          join tb_ventas v on v.id_venta = p.id_venta
                          join tb_formas_pago f on f.id_forma_pago = p.id_forma_pago
                         where v.id_caja = :id and v.estado = 'COBRADA'
                         group by f.id_forma_pago, f.nombre
                         order by f.id_forma_pago
                        """)
                .param("id", idCaja)
                .query((rs, n) -> new MontoFormaPagoDTO(rs.getShort("id_forma_pago"), rs.getString("nombre"), rs.getBigDecimal("monto")))
                .list();
        return jdbc.sql("""
                        select c.id_caja, c.abierta_en, c.cerrada_en, c.fondo_inicial, u.nombre_completo,
                               (select count(*) from tb_ventas v where v.id_caja = c.id_caja and v.estado = 'COBRADA') as ventas,
                               (select coalesce(sum(v.total), 0.00) from tb_ventas v
                                 where v.id_caja = c.id_caja and v.estado = 'COBRADA') as total_ventas
                          from tb_cajas c
                          join tb_usuarios u on u.id_usuario = c.id_usuario_apertura
                         where c.id_caja = :id
                        """)
                .param("id", idCaja)
                .query((rs, n) -> new CajaDTO(
                        rs.getInt("id_caja"),
                        hora(rs.getObject("abierta_en", OffsetDateTime.class)),
                        rs.getBigDecimal("fondo_inicial"),
                        rs.getString("nombre_completo"),
                        rs.getLong("ventas"),
                        rs.getBigDecimal("total_ventas"),
                        porForma,
                        efectivoEsperado(idCaja),
                        null,
                        hora(rs.getObject("cerrada_en", OffsetDateTime.class))))
                .single();
    }

    public List<Integer> porContar() {
        return jdbc.sql("""
                        select id_caja from tb_cajas
                         where estado = 'CERRADA' and efectivo_esperado is not null and efectivo_contado is null and id_usuario_cierre is null
                         order by cerrada_en, id_caja
                        """)
                .query(Integer.class)
                .list();
    }

    private static OffsetDateTime hora(OffsetDateTime valor) {
        return valor == null ? null : Fechas.local(valor).truncatedTo(ChronoUnit.SECONDS);
    }

    public BigDecimal efectivoEsperado(int idCaja) {
        return jdbc.sql("""
                        select c.fondo_inicial
                               + coalesce((select sum(p.monto)
                                             from tb_pagos p
                                             join tb_ventas v on v.id_venta = p.id_venta
                                             join tb_formas_pago f on f.id_forma_pago = p.id_forma_pago
                                            where v.id_caja = c.id_caja and f.cod_forma_pago_mh = '01'), 0)
                               - coalesce((select sum(r.monto)
                                             from tb_reembolsos r
                                             join tb_formas_pago f on f.id_forma_pago = r.id_forma_pago
                                            where r.id_caja = c.id_caja and f.cod_forma_pago_mh = '01'), 0) as esperado
                          from tb_cajas c
                         where c.id_caja = :id
                        """)
                .param("id", idCaja)
                .query(BigDecimal.class)
                .single();
    }
}

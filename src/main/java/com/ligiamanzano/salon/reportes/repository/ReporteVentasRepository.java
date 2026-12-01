package com.ligiamanzano.salon.reportes.repository;

import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.reportes.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class ReporteVentasRepository {

    public record Totales(BigDecimal servicios, BigDecimal productos, BigDecimal ganancia, long numeroVentas, BigDecimal reembolsos) {}

    private static final String LINEAS_DEL_RANGO = """
              from tb_detalle_ventas d
              join tb_ventas v on v.id_venta = d.id_venta
             where v.estado = 'COBRADA' and v.fecha_hora >= :ini and v.fecha_hora < :fin
            """;

    private final JdbcClient jdbc;

    public Totales totales(LocalDate desde, LocalDate hasta) {
        return jdbc.sql("""
                        select coalesce(sum(d.subtotal_sin_iva + d.iva) filter (where d.id_servicio is not null), 0.00) as servicios,
                               coalesce(sum(d.subtotal_sin_iva + d.iva) filter (where d.id_producto is not null), 0.00) as productos,
                               coalesce(sum(d.subtotal_sin_iva - coalesce(d.costo_peps, 0)) filter (where d.id_producto is not null), 0.00) as ganancia,
                               (select count(*) from tb_ventas x
                                 where x.estado = 'COBRADA' and x.fecha_hora >= :ini and x.fecha_hora < :fin) as numero,
                               (select coalesce(sum(r.monto), 0.00) from tb_reembolsos r
                                 where r.creado_en >= :ini and r.creado_en < :fin) as reembolsos
                        """ + LINEAS_DEL_RANGO)
                .param("ini", inicio(desde))
                .param("fin", inicio(hasta.plusDays(1)))
                .query((rs, n) -> new Totales(rs.getBigDecimal("servicios"), rs.getBigDecimal("productos"),
                        rs.getBigDecimal("ganancia"), rs.getLong("numero"), rs.getBigDecimal("reembolsos")))
                .single();
    }

    public List<VentaDiaDTO> porDia(LocalDate desde, LocalDate hasta) {
        return jdbc.sql("""
                        select g.dia::date as fecha,
                               coalesce((select sum(v.total) from tb_ventas v
                                          where v.estado = 'COBRADA'
                                            and (v.fecha_hora at time zone 'America/El_Salvador')::date = g.dia::date), 0.00) as total,
                               coalesce(h.abierto, false) as abierto
                          from generate_series(cast(:desde as date), cast(:hasta as date), interval '1 day') as g(dia)
                          left join tb_horarios h on h.dia_semana = extract(isodow from g.dia)
                         order by 1
                        """)
                .param("desde", desde)
                .param("hasta", hasta)
                .query((rs, n) -> new VentaDiaDTO(rs.getObject("fecha", LocalDate.class), rs.getBigDecimal("total"), rs.getBoolean("abierto")))
                .list();
    }

    public List<MontoFormaDTO> formasPago(LocalDate desde, LocalDate hasta) {
        return jdbc.sql("""
                        select f.id_forma_pago, f.nombre, sum(p.monto) as monto
                          from tb_pagos p
                          join tb_ventas v on v.id_venta = p.id_venta
                          join tb_formas_pago f on f.id_forma_pago = p.id_forma_pago
                         where v.estado = 'COBRADA' and v.fecha_hora >= :ini and v.fecha_hora < :fin
                         group by f.id_forma_pago, f.nombre
                        having sum(p.monto) > 0
                         order by monto desc, f.id_forma_pago
                        """)
                .param("ini", inicio(desde))
                .param("fin", inicio(hasta.plusDays(1)))
                .query((rs, n) -> new MontoFormaDTO(rs.getShort("id_forma_pago"), rs.getString("nombre"), rs.getBigDecimal("monto")))
                .list();
    }

    public List<VentasPersonaDTO> porPersona(LocalDate desde, LocalDate hasta) {
        return jdbc.sql("""
                        select e.id_empleado, e.nombre_empleado || ' ' || e.apellido as nombre,
                               count(*) filter (where d.id_servicio is not null) as servicios,
                               coalesce(sum(d.subtotal_sin_iva + d.iva) filter (where d.id_servicio is not null), 0.00) as monto_servicios,
                               coalesce(sum(d.cantidad) filter (where d.id_producto is not null), 0) as productos,
                               coalesce(sum(d.subtotal_sin_iva + d.iva) filter (where d.id_producto is not null), 0.00) as monto_productos
                        """ + LINEAS_DEL_RANGO.replace("join tb_ventas v on v.id_venta = d.id_venta",
                        "join tb_ventas v on v.id_venta = d.id_venta\n              join tb_empleados e on e.id_empleado = d.id_empleado") + """
                         group by e.id_empleado, e.nombre_empleado, e.apellido
                         order by monto_servicios desc, monto_productos desc, nombre
                        """)
                .param("ini", inicio(desde))
                .param("fin", inicio(hasta.plusDays(1)))
                .query((rs, n) -> new VentasPersonaDTO(rs.getInt("id_empleado"), rs.getString("nombre"), rs.getLong("servicios"),
                        rs.getBigDecimal("monto_servicios"), rs.getLong("productos"), rs.getBigDecimal("monto_productos")))
                .list();
    }

    public List<MasVendidoDTO> masVendidos(boolean servicios, LocalDate desde, LocalDate hasta, int cuantos) {
        String sql = servicios
                ? "select s.id_servicio as id, s.nombre_servicio as nombre, sum(d.cantidad) as veces, sum(d.subtotal_sin_iva + d.iva) as monto"
                + LINEAS_DEL_RANGO.replace("join tb_ventas v on v.id_venta = d.id_venta",
                        "join tb_ventas v on v.id_venta = d.id_venta\n              join tb_servicios s on s.id_servicio = d.id_servicio")
                + " group by s.id_servicio, s.nombre_servicio"
                : "select p.id_producto as id, p.nombre_producto as nombre, sum(d.cantidad) as veces, sum(d.subtotal_sin_iva + d.iva) as monto"
                + LINEAS_DEL_RANGO.replace("join tb_ventas v on v.id_venta = d.id_venta",
                        "join tb_ventas v on v.id_venta = d.id_venta\n              join tb_productos p on p.id_producto = d.id_producto")
                + " group by p.id_producto, p.nombre_producto";
        return jdbc.sql(sql + " order by monto desc, veces desc, nombre limit :cuantos")
                .param("ini", inicio(desde))
                .param("fin", inicio(hasta.plusDays(1)))
                .param("cuantos", cuantos)
                .query((rs, n) -> new MasVendidoDTO(rs.getInt("id"), rs.getString("nombre"), rs.getLong("veces"), rs.getBigDecimal("monto")))
                .list();
    }

    private static OffsetDateTime inicio(LocalDate fecha) {
        return Fechas.inicioDelDia(fecha);
    }
}

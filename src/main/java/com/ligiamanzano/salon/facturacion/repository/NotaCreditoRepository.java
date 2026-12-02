package com.ligiamanzano.salon.facturacion.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class NotaCreditoRepository {

    public record Ccf(int idDte, String tipoDte, String estado, LocalDate fecEmi, String codigoGeneracion, String numeroControl,
                      Integer idVenta, Integer idCliente, String receptor) {}

    public record LineaCcf(int idDetalleVenta, Integer idProducto, String descripcion, short codUnidadMedida, int cantidad,
                           BigDecimal subtotalSinIva, Integer tipoItem, String codigo, BigDecimal precioUni, int acreditada) {}

    public record PagoForma(short idFormaPago, String nombre, boolean pideReferencia, BigDecimal pagado, BigDecimal devuelto) {

        public BigDecimal disponible() {
            return pagado.subtract(devuelto);
        }
    }

    public record ComisionVenta(int idEmpleado, String tipo, BigDecimal porcentaje, BigDecimal monto, BigDecimal revertido) {}

    private final JdbcClient jdbc;

    public Optional<Ccf> bloquear(int idDte) {
        return jdbc.sql("""
                        select id_dte, tipo_dte, estado, fec_emi, upper(codigo_generacion::text) as codigo, numero_control, id_venta,
                               id_cliente, (json_dte->'receptor')::text as receptor
                          from tb_dtes
                         where id_dte = :id
                           for update
                        """)
                .param("id", idDte)
                .query((rs, n) -> new Ccf(rs.getInt("id_dte"), rs.getString("tipo_dte"), rs.getString("estado"),
                        rs.getObject("fec_emi", LocalDate.class), rs.getString("codigo"), rs.getString("numero_control"),
                        rs.getObject("id_venta", Integer.class), rs.getObject("id_cliente", Integer.class), rs.getString("receptor")))
                .optional();
    }

    public List<LineaCcf> lineas(int idCcf, int idVenta) {
        return jdbc.sql("""
                        with items as (
                              select (e->>'numItem')::int as n, (e->>'tipoItem')::int as tipo_item, e->>'codigo' as codigo,
                                     (e->>'precioUni')::numeric as precio
                                from tb_dtes d cross join jsonb_array_elements(d.json_dte->'cuerpoDocumento') e
                               where d.id_dte = :ccf),
                        det as (
                              select dv.*, row_number() over (order by dv.id_detalle_venta) as n
                                from tb_detalle_ventas dv
                               where dv.id_venta = :venta)
                        select det.id_detalle_venta, det.id_producto, det.descripcion, det.cod_unidad_medida, det.cantidad,
                               det.subtotal_sin_iva, i.tipo_item, i.codigo, i.precio,
                               coalesce((select sum(nd.cantidad) from tb_nc_detalle nd join tb_dtes nc on nc.id_dte = nd.id_dte
                                          where nd.id_detalle_venta = det.id_detalle_venta
                                            and nc.estado not in ('INVALIDADO', 'RECHAZADO')), 0) as acreditada
                          from det
                          left join items i on i.n = det.n
                         order by det.n
                        """)
                .param("ccf", idCcf)
                .param("venta", idVenta)
                .query((rs, n) -> new LineaCcf(rs.getInt("id_detalle_venta"), rs.getObject("id_producto", Integer.class),
                        rs.getString("descripcion"), rs.getShort("cod_unidad_medida"), rs.getInt("cantidad"),
                        rs.getBigDecimal("subtotal_sin_iva"), rs.getObject("tipo_item", Integer.class), rs.getString("codigo"),
                        rs.getBigDecimal("precio"), rs.getInt("acreditada")))
                .list();
    }

    public List<PagoForma> pagos(int idVenta) {
        return jdbc.sql("""
                        select f.id_forma_pago, f.nombre, f.pide_referencia, sum(p.monto) as pagado,
                               coalesce((select sum(r.monto) from tb_reembolsos r
                                          where r.id_venta = :venta and r.id_forma_pago = f.id_forma_pago), 0) as devuelto
                          from tb_pagos p
                          join tb_formas_pago f on f.id_forma_pago = p.id_forma_pago
                         where p.id_venta = :venta
                         group by f.id_forma_pago, f.nombre, f.pide_referencia
                        """)
                .param("venta", idVenta)
                .query((rs, n) -> new PagoForma(rs.getShort("id_forma_pago"), rs.getString("nombre"), rs.getBoolean("pide_referencia"),
                        rs.getBigDecimal("pagado"), rs.getBigDecimal("devuelto")))
                .list();
    }

    public Optional<ComisionVenta> comision(int idDetalleVenta) {
        return jdbc.sql("""
                        select c.id_empleado, c.tipo, c.porcentaje, c.monto,
                               coalesce((select sum(x.monto) from tb_comisiones x
                                          where x.id_detalle_venta = c.id_detalle_venta and x.motivo = 'NOTA_CREDITO'), 0) as revertido
                          from tb_comisiones c
                         where c.id_detalle_venta = :d and c.motivo = 'VENTA'
                        """)
                .param("d", idDetalleVenta)
                .query((rs, n) -> new ComisionVenta(rs.getInt("id_empleado"), rs.getString("tipo"), rs.getBigDecimal("porcentaje"),
                        rs.getBigDecimal("monto"), rs.getBigDecimal("revertido")))
                .optional();
    }
}

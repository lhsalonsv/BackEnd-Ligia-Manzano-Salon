package com.ligiamanzano.salon.facturacion.repository;

import com.ligiamanzano.salon.facturacion.hacienda.RespuestaHacienda;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class InvalidacionRepository {

    public record Documento(int idDte, String tipoDte, int version, String estado, LocalDate fecEmi, String codigoGeneracion,
                            String numeroControl, String selloRecibido, OffsetDateTime fhProcesamiento, Integer idVenta,
                            Integer idCliente, BigDecimal totalGravada, BigDecimal totalIva, BigDecimal totalPagar, String json) {}

    public record NuevaInvalidacion(int idDte, Integer idDteReemplazo, UUID codigoGeneracion, LocalDate fecEmi, LocalTime horEmi,
                                    short tipoAnulacion, String motivo, String nombreResponsable, String tipDocResponsable,
                                    String numDocResponsable, String nombreSolicita, String tipDocSolicita, String numDocSolicita,
                                    int idUsuario, String json) {}

    public record LineaVendida(int idDetalleVenta, Integer idProducto, int cantidad, BigDecimal subtotalSinIva) {}

    private final JdbcClient jdbc;

    public Optional<Documento> bloquear(int idDte) {
        return jdbc.sql("""
                        select id_dte, tipo_dte, version, estado, fec_emi, upper(codigo_generacion::text) as codigo, numero_control,
                               sello_recibido, fh_procesamiento, id_venta, id_cliente, total_gravada, total_iva, total_pagar,
                               json_dte::text as json
                          from tb_dtes
                         where id_dte = :id
                           for update
                        """)
                .param("id", idDte)
                .query((rs, n) -> new Documento(rs.getInt("id_dte"), rs.getString("tipo_dte"), rs.getInt("version"),
                        rs.getString("estado"), rs.getObject("fec_emi", LocalDate.class), rs.getString("codigo"),
                        rs.getString("numero_control"), rs.getString("sello_recibido"),
                        rs.getObject("fh_procesamiento", OffsetDateTime.class), rs.getObject("id_venta", Integer.class),
                        rs.getObject("id_cliente", Integer.class), rs.getBigDecimal("total_gravada"), rs.getBigDecimal("total_iva"),
                        rs.getBigDecimal("total_pagar"), rs.getString("json")))
                .optional();
    }

    public Optional<Integer> reemplazoAnterior(int idDte, Integer idCliente) {
        return jdbc.sql("""
                        select r.id_dte
                          from tb_dtes_invalidaciones i
                          join tb_dtes r on r.id_dte = i.id_dte_reemplazo
                         where i.id_dte = :id and i.estado = 'RECHAZADO' and r.estado = 'PROCESADO'
                           and r.id_cliente is not distinct from cast(:cliente as integer)
                         order by i.creado_en desc, i.id_dte_invalidacion desc
                         limit 1
                        """)
                .param("id", idDte)
                .param("cliente", idCliente)
                .query(Integer.class)
                .optional();
    }

    public int insertar(NuevaInvalidacion i) {
        return jdbc.sql("""
                        insert into tb_dtes_invalidaciones (id_dte, id_dte_reemplazo, codigo_generacion, fec_emi, hor_emi, tipo_anulacion,
                                                            motivo_anulacion, nombre_responsable, tip_doc_responsable, num_doc_responsable,
                                                            nombre_solicita, tip_doc_solicita, num_doc_solicita, id_usuario, json_evento)
                        values (:dte, :reemplazo, :codigo, :fecEmi, :horEmi, :tipo, :motivo, :responsable, :tipResponsable, :numResponsable,
                                :solicita, :tipSolicita, :numSolicita, :usuario, cast(:json as jsonb))
                        returning id_dte_invalidacion
                        """)
                .param("dte", i.idDte()).param("reemplazo", i.idDteReemplazo()).param("codigo", i.codigoGeneracion())
                .param("fecEmi", i.fecEmi()).param("horEmi", i.horEmi()).param("tipo", i.tipoAnulacion()).param("motivo", i.motivo())
                .param("responsable", i.nombreResponsable()).param("tipResponsable", i.tipDocResponsable())
                .param("numResponsable", i.numDocResponsable()).param("solicita", i.nombreSolicita())
                .param("tipSolicita", i.tipDocSolicita()).param("numSolicita", i.numDocSolicita()).param("usuario", i.idUsuario())
                .param("json", i.json())
                .query(Integer.class)
                .single();
    }

    public void resultadoInvalidacion(int idInvalidacion, RespuestaHacienda r, String observaciones) {
        jdbc.sql("""
                update tb_dtes_invalidaciones
                   set estado = :estado, sello_recibido = :sello, fh_procesamiento = :fh, descripcion_msg = :descripcion,
                       observaciones = cast(:observaciones as jsonb)
                 where id_dte_invalidacion = :id
                """)
                .param("estado", r.procesado() ? RespuestaHacienda.PROCESADO : RespuestaHacienda.RECHAZADO)
                .param("sello", r.selloRecibido()).param("fh", r.fhProcesamiento()).param("descripcion", r.descripcionMsg())
                .param("observaciones", observaciones).param("id", idInvalidacion)
                .update();
    }

    public void resultadoDte(int idDte, RespuestaHacienda r) {
        jdbc.sql("""
                update tb_dtes set estado = :estado, sello_recibido = :sello, fh_procesamiento = :fh,
                                   dte_firmado = coalesce(cast(:firmado as text), dte_firmado)
                 where id_dte = :id""")
                .param("estado", r.procesado() ? RespuestaHacienda.PROCESADO : RespuestaHacienda.RECHAZADO)
                .param("sello", r.procesado() ? r.selloRecibido() : null)
                .param("fh", r.fhProcesamiento())
                .param("firmado", r.documentoFirmado())
                .param("id", idDte)
                .update();
    }

    public void registrarTransmision(Integer idDte, Integer idInvalidacion, String servicio, RespuestaHacienda r, String observaciones) {
        jdbc.sql("""
                insert into tb_dtes_transmisiones (id_dte, id_dte_invalidacion, intento, servicio, http_status, estado, sello_recibido,
                                                   fh_procesamiento, clasifica_msg, codigo_msg, descripcion_msg, observaciones)
                values (:dte, :invalidacion,
                        (select coalesce(max(intento), 0) + 1 from tb_dtes_transmisiones
                          where id_dte is not distinct from cast(:dte as integer)
                            and id_dte_invalidacion is not distinct from cast(:invalidacion as integer)),
                        :servicio, :http, :estado, :sello, :fh, :clasifica, :codigoMsg, :descripcion, cast(:observaciones as jsonb))
                """)
                .param("dte", idDte).param("invalidacion", idInvalidacion).param("servicio", servicio)
                .param("http", r.httpStatus()).param("estado", r.estado()).param("sello", r.selloRecibido())
                .param("fh", r.fhProcesamiento()).param("clasifica", r.clasificaMsg()).param("codigoMsg", r.codigoMsg())
                .param("descripcion", r.descripcionMsg()).param("observaciones", observaciones)
                .update();
    }

    public void marcarInvalidado(int idDte) {
        jdbc.sql("update tb_dtes set estado = 'INVALIDADO' where id_dte = :id").param("id", idDte).update();
    }

    public void anularVenta(int idVenta, String motivo, int idUsuario) {
        jdbc.sql("""
                update tb_ventas set estado = 'ANULADA', anulada_en = now(), id_usuario_anula = :usuario, motivo_anulacion = :motivo
                 where id_venta = :venta
                """)
                .param("usuario", idUsuario).param("motivo", motivo).param("venta", idVenta)
                .update();
    }

    public List<LineaVendida> lineasVendidas(int idVenta) {
        return jdbc.sql("""
                        select id_detalle_venta, id_producto, cantidad, subtotal_sin_iva
                          from tb_detalle_ventas where id_venta = :venta
                         order by id_detalle_venta
                        """)
                .param("venta", idVenta)
                .query((rs, n) -> new LineaVendida(rs.getInt("id_detalle_venta"), rs.getObject("id_producto", Integer.class),
                        rs.getInt("cantidad"), rs.getBigDecimal("subtotal_sin_iva")))
                .list();
    }
}

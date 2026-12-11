package com.ligiamanzano.salon.facturacion.repository;

import com.ligiamanzano.salon.facturacion.hacienda.HaciendaClient.RespuestaEvento;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class EventoContingenciaRepository {

    public static final short SIN_SISTEMA_DE_HACIENDA = 1;

    public record Responsable(String nombre, String tipoDocumento, String numDocumento) {}

    public record Contingencia(int idContingencia, String codigoGeneracion, LocalDate fInicio, LocalTime hInicio, LocalDate fFin,
                               LocalTime hFin, short tipoContingencia, String motivo, Responsable responsable, String estado) {}

    public record Documento(int idDte, String tipoDte, int version, String ambiente, String codigoGeneracion, String numeroControl,
                            String json) {}

    public record LoteEnviado(String codigoLote, String ambiente) {}

    private final JdbcClient jdbc;

    public Optional<Integer> abierta() {
        return jdbc.sql("""
                        select id_contingencia from tb_contingencias
                         where f_fin is null
                         order by id_contingencia desc
                         limit 1
                           for update
                        """)
                .query(Integer.class).optional();
    }

    public int crear(int idEmisor, UUID codigo, LocalDate fInicio, LocalTime hInicio, short tipo, Responsable r) {
        return jdbc.sql("""
                        insert into tb_contingencias (id_emisor, codigo_generacion, f_inicio, h_inicio, tipo_contingencia,
                                                      nombre_responsable, tipo_doc_responsable, num_doc_responsable)
                        values (:emisor, :codigo, :f, :h, :tipo, :nombre, :tipoDoc, :numDoc)
                        returning id_contingencia
                        """)
                .param("emisor", idEmisor).param("codigo", codigo).param("f", fInicio).param("h", hInicio).param("tipo", tipo)
                .param("nombre", r.nombre()).param("tipoDoc", r.tipoDocumento()).param("numDoc", r.numDocumento())
                .query(Integer.class).single();
    }

    public void cerrar(int idContingencia, LocalDate fFin, LocalTime hFin) {
        jdbc.sql("update tb_contingencias set f_fin = :f, h_fin = :h where id_contingencia = :id and f_fin is null")
                .param("f", fFin).param("h", hFin).param("id", idContingencia).update();
    }

    public void pasarAContingencia(int idDte, int idContingencia, short tipo, String json) {
        jdbc.sql("""
                update tb_dtes set estado = 'CONTINGENCIA', id_contingencia = :c, tipo_modelo = 2, tipo_operacion = 2,
                                   tipo_contingencia = :tipo, json_dte = cast(:json as jsonb)
                 where id_dte = :id
                """)
                .param("c", idContingencia).param("tipo", tipo).param("json", json).param("id", idDte).update();
        jdbc.sql("""
                update tb_contingencias c set f_inicio = d.fec_emi, h_inicio = d.hor_emi
                  from tb_dtes d
                 where d.id_dte = :id and c.id_contingencia = :c and c.estado <> 'RECIBIDO'
                   and d.fec_emi + d.hor_emi < c.f_inicio + c.h_inicio
                """)
                .param("c", idContingencia).param("id", idDte).update();
    }

    public void volverAEnvioNormal(int idDte, String json) {
        jdbc.sql("""
                update tb_dtes set tipo_modelo = 1, tipo_operacion = 1, tipo_contingencia = null, json_dte = cast(:json as jsonb)
                 where id_dte = :id
                """)
                .param("json", json).param("id", idDte).update();
    }

    public Optional<Responsable> responsableDeRecepcion() {
        return jdbc.sql("""
                        select trim(e.nombre_empleado || ' ' || coalesce(e.apellido, '')) as nombre, e.dui
                          from tb_empleados e
                          join tb_usuarios u on u.id_usuario = e.id_usuario
                         where e.activo and u.activo and e.dui is not null and u.id_rol = 2
                         order by e.id_empleado
                         limit 1
                        """)
                .query((rs, n) -> new Responsable(rs.getString("nombre"), "13", rs.getString("dui").trim()))
                .optional();
    }

    public List<Integer> porEnviarEvento(boolean conRechazados) {
        return jdbc.sql("""
                        select c.id_contingencia from tb_contingencias c
                         where c.f_fin is not null and (c.estado = 'PENDIENTE' or (:rechazados and c.estado = 'RECHAZADO'))
                           and exists (select 1 from tb_dtes d where d.id_contingencia = c.id_contingencia and d.estado = 'CONTINGENCIA')
                         order by c.id_contingencia
                        """)
                .param("rechazados", conRechazados)
                .query(Integer.class).list();
    }

    public List<Integer> porEnviarLote() {
        return jdbc.sql("""
                        select c.id_contingencia from tb_contingencias c
                         where c.estado = 'RECIBIDO'
                           and exists (select 1 from tb_dtes d where d.id_contingencia = c.id_contingencia and d.estado = 'CONTINGENCIA'
                                          and not exists (select 1 from tb_dtes_transmisiones t
                                                           where t.id_dte = d.id_dte and t.servicio = 'LOTE' and t.codigo_lote_mh is not null))
                         order by c.id_contingencia
                        """)
                .query(Integer.class).list();
    }

    public Optional<Contingencia> bloquear(int idContingencia) {
        return jdbc.sql("""
                        select id_contingencia, upper(codigo_generacion::text) as codigo, f_inicio, h_inicio, f_fin, h_fin,
                               tipo_contingencia, motivo_contingencia, nombre_responsable, tipo_doc_responsable, num_doc_responsable, estado
                          from tb_contingencias where id_contingencia = :id
                           for update skip locked
                        """)
                .param("id", idContingencia)
                .query((rs, n) -> new Contingencia(rs.getInt("id_contingencia"), rs.getString("codigo"),
                        rs.getObject("f_inicio", LocalDate.class), rs.getObject("h_inicio", LocalTime.class),
                        rs.getObject("f_fin", LocalDate.class), rs.getObject("h_fin", LocalTime.class),
                        rs.getShort("tipo_contingencia"), rs.getString("motivo_contingencia"),
                        new Responsable(rs.getString("nombre_responsable"), rs.getString("tipo_doc_responsable").trim(),
                                rs.getString("num_doc_responsable")), rs.getString("estado")))
                .optional();
    }

    public List<Documento> documentos(int idContingencia, boolean sinLote) {
        return jdbc.sql("""
                        select d.id_dte, d.tipo_dte, d.version, d.ambiente, upper(d.codigo_generacion::text) as codigo, d.numero_control,
                               d.json_dte::text as json
                          from tb_dtes d
                         where d.id_contingencia = :c and d.estado = 'CONTINGENCIA'
                           and (not :sinLote or not exists (select 1 from tb_dtes_transmisiones t
                                                             where t.id_dte = d.id_dte and t.servicio = 'LOTE' and t.codigo_lote_mh is not null))
                         order by d.id_dte
                         limit 1000
                        """)
                .param("c", idContingencia).param("sinLote", sinLote)
                .query((rs, n) -> new Documento(rs.getInt("id_dte"), rs.getString("tipo_dte"), rs.getInt("version"),
                        rs.getString("ambiente").trim(), rs.getString("codigo"), rs.getString("numero_control"), rs.getString("json")))
                .list();
    }

    public void nuevoCodigo(int idContingencia, UUID codigo) {
        jdbc.sql("update tb_contingencias set codigo_generacion = :codigo where id_contingencia = :id")
                .param("codigo", codigo).param("id", idContingencia).update();
    }

    public void resultadoEvento(int idContingencia, LocalDate fTransmision, LocalTime hTransmision, String jsonEvento,
                                RespuestaEvento r, String observaciones) {
        jdbc.sql("""
                update tb_contingencias set f_transmision = :f, h_transmision = :h, json_evento = cast(:json as jsonb),
                                            evento_firmado = :firmado, estado = :estado, sello_recibido = :sello,
                                            fh_recepcion = :fh, mensaje = :mensaje, observaciones = cast(:obs as jsonb)
                 where id_contingencia = :id
                """)
                .param("f", fTransmision).param("h", hTransmision).param("json", jsonEvento).param("firmado", r.documentoFirmado())
                .param("estado", r.recibido() ? "RECIBIDO" : "RECHAZADO").param("sello", r.selloRecibido())
                .param("fh", r.fechaHora()).param("mensaje", recortar(r.mensaje())).param("obs", observaciones)
                .param("id", idContingencia).update();
        jdbc.sql("""
                insert into tb_dtes_transmisiones (id_contingencia, intento, servicio, http_status, estado, sello_recibido,
                                                   fh_procesamiento, descripcion_msg, observaciones)
                values (:id, (select coalesce(max(intento), 0) + 1 from tb_dtes_transmisiones where id_contingencia = :id),
                        'CONTINGENCIA', :http, :estado, :sello, :fh, :mensaje, cast(:obs as jsonb))
                """)
                .param("id", idContingencia).param("http", r.httpStatus()).param("estado", r.recibido() ? "RECIBIDO" : "RECHAZADO")
                .param("sello", r.selloRecibido()).param("fh", r.fechaHora()).param("mensaje", recortar(r.mensaje()))
                .param("obs", observaciones).update();
    }

    public void eventoSinRespuesta(int idContingencia) {
        jdbc.sql("""
                insert into tb_dtes_transmisiones (id_contingencia, intento, servicio, error)
                values (:id, (select coalesce(max(intento), 0) + 1 from tb_dtes_transmisiones where id_contingencia = :id),
                        'CONTINGENCIA', 'Hacienda no respondió')
                """)
                .param("id", idContingencia).update();
    }

    public void registrarLote(int idDte, String idEnvio, String codigoLote, Integer httpStatus, String estado, String mensaje,
                              String firmado) {
        jdbc.sql("""
                insert into tb_dtes_transmisiones (id_dte, intento, servicio, id_envio, codigo_lote_mh, http_status, estado, descripcion_msg,
                                                   error)
                values (:dte, (select coalesce(max(intento), 0) + 1 from tb_dtes_transmisiones where id_dte = :dte),
                        'LOTE', :envio, cast(:lote as uuid), :http, :estado, :mensaje, :error)
                """)
                .param("dte", idDte).param("envio", idEnvio).param("lote", codigoLote).param("http", httpStatus)
                .param("estado", estado).param("mensaje", recortar(mensaje))
                .param("error", httpStatus == null ? "Hacienda no respondió" : null).update();
        if (firmado != null) {
            jdbc.sql("update tb_dtes set dte_firmado = :f where id_dte = :id").param("f", firmado).param("id", idDte).update();
        }
    }

    public List<LoteEnviado> lotesPorConsultar() {
        return jdbc.sql("""
                        select distinct upper(t.codigo_lote_mh::text) as lote, d.ambiente
                          from tb_dtes_transmisiones t join tb_dtes d on d.id_dte = t.id_dte
                         where t.servicio = 'LOTE' and t.codigo_lote_mh is not null and d.estado = 'CONTINGENCIA'
                        """)
                .query((rs, n) -> new LoteEnviado(rs.getString("lote"), rs.getString("ambiente").trim())).list();
    }

    public List<Documento> documentosDelLote(String codigoLote) {
        return jdbc.sql("""
                        select distinct d.id_dte, d.tipo_dte, d.version, d.ambiente, upper(d.codigo_generacion::text) as codigo,
                               d.numero_control, d.json_dte::text as json
                          from tb_dtes d join tb_dtes_transmisiones t on t.id_dte = d.id_dte
                         where t.servicio = 'LOTE' and t.codigo_lote_mh = cast(:lote as uuid) and d.estado = 'CONTINGENCIA'
                        """)
                .param("lote", codigoLote)
                .query((rs, n) -> new Documento(rs.getInt("id_dte"), rs.getString("tipo_dte"), rs.getInt("version"),
                        rs.getString("ambiente").trim(), rs.getString("codigo"), rs.getString("numero_control"), rs.getString("json")))
                .list();
    }

    public boolean ultimoIntentoFallidoReciente() {
        return jdbc.sql("""
                        select exists (select 1 from tb_contingencias where f_fin is null)
                           and coalesce((select t.http_status is null and t.enviado_en > now() - interval '5 minutes'
                                           from tb_dtes_transmisiones t
                                          order by t.enviado_en desc, t.id_dte_transmision desc limit 1), false)
                        """)
                .query(Boolean.class).single();
    }

    private static String recortar(String texto) {
        return texto == null || texto.length() <= 300 ? texto : texto.substring(0, 300);
    }
}

package com.ligiamanzano.salon.facturacion.repository;

import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.facturacion.dto.ContingenciaAbiertaDTO;
import com.ligiamanzano.salon.facturacion.dto.DocumentoDteDTO;
import com.ligiamanzano.salon.facturacion.dto.DteDetalleDTO;
import com.ligiamanzano.salon.facturacion.dto.HaciendaDTO;
import com.ligiamanzano.salon.facturacion.dto.RechazadoDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class DteConsultaRepository {

    private static final String TIPO_DUI = "13";
    private static final java.util.Set<String> MINUSCULAS = java.util.Set.of("de", "del", "la", "las", "los", "el", "y");
    private static final int HORAS_PARA_CORREGIR = 24;
    private static final int HORAS_PARA_EL_EVENTO = 24;
    private static final int HORAS_PARA_EL_LOTE = 72;
    private static final String COLUMNAS = """
            select d.id_dte, d.tipo_dte, d.numero_control, upper(d.codigo_generacion::text) as codigo, d.estado, d.fec_emi, d.hor_emi,
                   d.receptor_nombre, d.total_pagar, d.id_venta, d.id_dte_relacionado
            """;

    private final JdbcClient jdbc;

    public List<DocumentoDteDTO> entre(LocalDate desde, LocalDate hasta) {
        return jdbc.sql(COLUMNAS + """
                          from tb_dtes d
                         where d.fec_emi between :desde and :hasta
                         order by d.fec_emi desc, d.hor_emi desc, d.id_dte desc
                        """)
                .param("desde", desde)
                .param("hasta", hasta)
                .query((rs, n) -> documento(rs))
                .list();
    }

    public List<DocumentoDteDTO> buscar(String texto, int maximo) {
        String patron = "%" + texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return jdbc.sql(COLUMNAS + """
                          from tb_dtes d
                         where unaccent(lower(coalesce(d.receptor_nombre, ''))) like unaccent(lower(:patron))
                            or lower(d.numero_control) like lower(:patron)
                            or lower(d.codigo_generacion::text) like lower(:patron)
                         order by d.fec_emi desc, d.hor_emi desc, d.id_dte desc
                         limit :maximo
                        """)
                .param("patron", patron)
                .param("maximo", maximo)
                .query((rs, n) -> documento(rs))
                .list();
    }

    public List<RechazadoDTO> rechazados() {
        return rechazados("and not exists (select 1 from tb_dtes n where n.id_dte_relacionado = d.id_dte and n.tipo_dte <> '05')", 0);
    }

    private List<RechazadoDTO> rechazados(String condicion, int idDte) {
        return jdbc.sql(COLUMNAS + """
                               , t.descripcion_msg,
                               case when jsonb_typeof(t.observaciones) = 'array'
                                    then array(select jsonb_array_elements_text(t.observaciones)) end as observaciones,
                               coalesce(t.fh_procesamiento, t.enviado_en) as rechazado_en
                          from tb_dtes d
                          left join lateral (
                                select * from tb_dtes_transmisiones x
                                 where x.id_dte = d.id_dte
                                 order by x.enviado_en desc, x.id_dte_transmision desc
                                 limit 1
                          ) t on true
                         where d.estado = 'RECHAZADO' and (:id = 0 or d.id_dte = :id)
                        """ + condicion + """
                         order by rechazado_en desc nulls last, d.id_dte desc
                        """)
                .param("id", idDte)
                .query((rs, n) -> {
                    DocumentoDteDTO d = documento(rs);
                    OffsetDateTime rechazado = local(rs.getObject("rechazado_en", OffsetDateTime.class));
                    return new RechazadoDTO(d.idDte(), d.tipoDte(), d.numeroControl(), d.codigoGeneracion(), d.estado(), d.fecEmi(),
                            d.horEmi(), d.receptorNombre(), d.totalPagar(), d.idVenta(), d.idDteRelacionado(),
                            rs.getString("descripcion_msg"), textos(rs.getArray("observaciones")), rechazado,
                            rechazado == null ? null : rechazado.plusHours(HORAS_PARA_CORREGIR));
                })
                .list();
    }

    public HaciendaDTO hacienda() {
        return jdbc.sql("""
                        select enviado_en, http_status
                          from tb_dtes_transmisiones
                         order by enviado_en desc, id_dte_transmision desc
                         limit 1
                        """)
                .query((rs, n) -> new HaciendaDTO(rs.getObject("http_status") != null,
                        local(rs.getObject("enviado_en", OffsetDateTime.class)), null))
                .optional()
                .orElse(new HaciendaDTO(null, null, null));
    }

    public Optional<ContingenciaAbiertaDTO> contingenciaAbierta() {
        return jdbc.sql("""
                        select c.f_inicio, c.h_inicio, c.f_fin, c.h_fin, c.tipo_contingencia, c.motivo_contingencia, c.fh_recepcion,
                               (select count(*) from tb_dtes x where x.id_contingencia = c.id_contingencia) as documentos,
                               (select coalesce(sum(x.total_pagar), 0.00) from tb_dtes x where x.id_contingencia = c.id_contingencia) as total
                          from tb_contingencias c
                         where c.f_fin is null
                            or exists (select 1 from tb_dtes x where x.id_contingencia = c.id_contingencia and x.estado = 'CONTINGENCIA')
                         order by c.f_inicio desc, c.h_inicio desc, c.id_contingencia desc
                         limit 1
                        """)
                .query((rs, n) -> {
                    OffsetDateTime fin = momento(rs.getObject("f_fin", LocalDate.class), rs.getObject("h_fin", LocalTime.class));
                    OffsetDateTime recibido = local(rs.getObject("fh_recepcion", OffsetDateTime.class));
                    return new ContingenciaAbiertaDTO(
                            momento(rs.getObject("f_inicio", LocalDate.class), rs.getObject("h_inicio", LocalTime.class)),
                            fin,
                            rs.getShort("tipo_contingencia"),
                            rs.getString("motivo_contingencia"),
                            rs.getLong("documentos"),
                            rs.getBigDecimal("total"),
                            recibido,
                            fin == null ? null : fin.plusHours(HORAS_PARA_EL_EVENTO),
                            recibido == null ? null : recibido.plusHours(HORAS_PARA_EL_LOTE));
                })
                .optional();
    }

    public record Fila(DocumentoDteDTO documento, Integer idCliente, String ambiente, String selloRecibido, OffsetDateTime fhProcesamiento,
                       String receptorCorreo, OffsetDateTime correoEnviadoEn, String cobradoPor, BigDecimal totalGravada,
                       BigDecimal totalIva, BigDecimal ivaRetenido, String json, String dteFirmado) {}

    public Optional<Fila> fila(int idDte) {
        return jdbc.sql(COLUMNAS + """
                               , d.id_cliente, d.ambiente, d.sello_recibido, d.fh_procesamiento, d.receptor_correo, d.correo_enviado_en,
                               u.nombre_completo as cobrado_por, d.total_gravada, d.total_iva, d.iva_retenido,
                               d.json_dte::text as json, d.dte_firmado
                          from tb_dtes d
                          join tb_usuarios u on u.id_usuario = d.id_usuario
                         where d.id_dte = :id
                        """)
                .param("id", idDte)
                .query((rs, n) -> new Fila(documento(rs), rs.getObject("id_cliente", Integer.class), texto(rs, "ambiente"),
                        texto(rs, "sello_recibido"), local(rs.getObject("fh_procesamiento", OffsetDateTime.class)),
                        rs.getString("receptor_correo"), local(rs.getObject("correo_enviado_en", OffsetDateTime.class)),
                        rs.getString("cobrado_por"), rs.getBigDecimal("total_gravada"), rs.getBigDecimal("total_iva"),
                        rs.getBigDecimal("iva_retenido"), rs.getString("json"), rs.getString("dte_firmado")))
                .optional();
    }

    public List<DteDetalleDTO.Linea> lineas(int idDte, Integer idVenta, String tipoDte, boolean conAcreditada) {
        return jdbc.sql("""
                        with items as (
                              select (e->>'numItem')::int as n, e
                                from tb_dtes d cross join jsonb_array_elements(d.json_dte->'cuerpoDocumento') e
                               where d.id_dte = :id),
                        det as (
                              select dv.id_detalle_venta, dv.id_producto, dv.id_empleado,
                                     row_number() over (order by dv.id_detalle_venta) as n
                                from tb_detalle_ventas dv
                               where dv.id_venta = :venta and :tipo <> '05'
                              union all
                              select dv.id_detalle_venta, dv.id_producto, dv.id_empleado,
                                     row_number() over (order by nd.id_nc_detalle) as n
                                from tb_nc_detalle nd join tb_detalle_ventas dv on dv.id_detalle_venta = nd.id_detalle_venta
                               where nd.id_dte = :id and :tipo = '05')
                        select det.id_detalle_venta,
                               case when det.id_producto is not null or i.e->>'tipoItem' = '1' then 'PRODUCTO' else 'SERVICIO' end as tipo,
                               i.e->>'descripcion' as descripcion, (i.e->>'cantidad')::numeric as cantidad,
                               (i.e->>'precioUni')::numeric as precio, (i.e->>'montoDescu')::numeric as descu,
                               (i.e->>'ventaGravada')::numeric as venta, trim(em.nombre_empleado || ' ' || em.apellido) as empleado,
                               case when :acreditada then coalesce((select sum(nd.cantidad) from tb_nc_detalle nd
                                                                      join tb_dtes nc on nc.id_dte = nd.id_dte
                                                                     where nd.id_detalle_venta = det.id_detalle_venta
                                                                       and nc.estado not in ('INVALIDADO', 'RECHAZADO')), 0)
                                    else 0 end as acreditada
                          from items i
                          left join det on det.n = i.n
                          left join tb_empleados em on em.id_empleado = det.id_empleado
                         order by i.n
                        """)
                .param("id", idDte)
                .param("venta", idVenta)
                .param("tipo", tipoDte)
                .param("acreditada", conAcreditada)
                .query((rs, n) -> new DteDetalleDTO.Linea(rs.getObject("id_detalle_venta", Integer.class), rs.getString("tipo"),
                        rs.getString("descripcion"), rs.getBigDecimal("cantidad"), rs.getBigDecimal("precio"),
                        rs.getBigDecimal("descu"), rs.getBigDecimal("venta"), rs.getString("empleado"), rs.getLong("acreditada")))
                .list();
    }

    public List<DteDetalleDTO.Pago> pagos(int idVenta) {
        return jdbc.sql("""
                        select p.id_forma_pago, f.nombre, p.monto, f.pide_referencia
                          from tb_pagos p join tb_formas_pago f on f.id_forma_pago = p.id_forma_pago
                         where p.id_venta = :venta
                         order by p.id_pago
                        """)
                .param("venta", idVenta)
                .query((rs, n) -> new DteDetalleDTO.Pago(rs.getShort("id_forma_pago"), rs.getString("nombre"), rs.getBigDecimal("monto"),
                        rs.getBoolean("pide_referencia")))
                .list();
    }

    public List<DteDetalleDTO.NotaCredito> notasCredito(int idDte) {
        return jdbc.sql("""
                        select id_dte, numero_control, estado, fec_emi, total_pagar
                          from tb_dtes where id_dte_relacionado = :id and tipo_dte = '05'
                         order by id_dte
                        """)
                .param("id", idDte)
                .query((rs, n) -> new DteDetalleDTO.NotaCredito(rs.getInt("id_dte"), rs.getString("numero_control"), rs.getString("estado"),
                        rs.getObject("fec_emi", LocalDate.class), rs.getBigDecimal("total_pagar")))
                .list();
    }

    public Optional<DteDetalleDTO.Relacionado> relacionado(int idDte) {
        return jdbc.sql("select id_dte, tipo_dte, numero_control, upper(codigo_generacion::text) as codigo, fec_emi from tb_dtes where id_dte = :id")
                .param("id", idDte)
                .query((rs, n) -> new DteDetalleDTO.Relacionado(rs.getInt("id_dte"), rs.getString("tipo_dte"), rs.getString("numero_control"),
                        rs.getString("codigo"), rs.getObject("fec_emi", LocalDate.class)))
                .optional();
    }

    public Optional<DteDetalleDTO.Invalidacion> invalidacion(int idDte) {
        return jdbc.sql("""
                        select i.tipo_anulacion, i.motivo_anulacion, i.estado, i.creado_en, i.nombre_responsable, i.nombre_solicita,
                               i.id_dte_reemplazo, r.numero_control as numero_reemplazo
                          from tb_dtes_invalidaciones i
                          left join tb_dtes r on r.id_dte = i.id_dte_reemplazo
                         where i.id_dte = :id
                         order by i.creado_en desc, i.id_dte_invalidacion desc
                         limit 1
                        """)
                .param("id", idDte)
                .query((rs, n) -> new DteDetalleDTO.Invalidacion(rs.getShort("tipo_anulacion"), rs.getString("motivo_anulacion"),
                        rs.getString("estado"), local(rs.getObject("creado_en", OffsetDateTime.class)), rs.getString("nombre_responsable"),
                        rs.getString("nombre_solicita"),
                        rs.getObject("id_dte_reemplazo") == null ? null
                                : new DteDetalleDTO.Referencia(rs.getInt("id_dte_reemplazo"), rs.getString("numero_reemplazo"))))
                .optional();
    }

    public Optional<DteDetalleDTO.Referencia> reemplazaA(int idDte) {
        return jdbc.sql("""
                        select id_dte, numero_control from (
                               select d.id_dte, d.numero_control, i.creado_en
                                 from tb_dtes_invalidaciones i join tb_dtes d on d.id_dte = i.id_dte
                                where i.id_dte_reemplazo = :id
                               union all
                               select r.id_dte, r.numero_control, n.creado_en
                                 from tb_dtes n join tb_dtes r on r.id_dte = n.id_dte_relacionado
                                where n.id_dte = :id and n.tipo_dte <> '05'
                         ) x
                         order by creado_en desc
                         limit 1
                        """)
                .param("id", idDte)
                .query((rs, n) -> new DteDetalleDTO.Referencia(rs.getInt("id_dte"), rs.getString("numero_control")))
                .optional();
    }

    public boolean tieneInvalidacionViva(int idDte) {
        return jdbc.sql("select exists (select 1 from tb_dtes_invalidaciones where id_dte = :id and estado <> 'RECHAZADO')")
                .param("id", idDte).query(Boolean.class).single();
    }

    public Optional<DteDetalleDTO.Referencia> emitidoDeNuevo(int idDte) {
        return jdbc.sql("""
                        select id_dte, numero_control from tb_dtes
                         where id_dte_relacionado = :id and tipo_dte <> '05'
                         order by id_dte desc
                         limit 1
                        """)
                .param("id", idDte)
                .query((rs, n) -> new DteDetalleDTO.Referencia(rs.getInt("id_dte"), rs.getString("numero_control")))
                .optional();
    }

    public boolean tieneNotaCreditoVigente(int idDte) {
        return jdbc.sql("""
                        select exists (select 1 from tb_dtes where id_dte_relacionado = :id and tipo_dte = '05'
                                                             and estado in ('PROCESADO', 'CONTINGENCIA'))
                        """)
                .param("id", idDte).query(Boolean.class).single();
    }

    public Optional<DteDetalleDTO.Rechazo> rechazo(int idDte) {
        return rechazados("", idDte).stream()
                .findFirst()
                .map(r -> new DteDetalleDTO.Rechazo(r.descripcionMsg(), r.observaciones(), r.rechazadoEn(), r.corregirHasta()));
    }

    public Optional<DteDetalleDTO.Responsable> responsable(int idUsuario) {
        return jdbc.sql("""
                        select trim(nombre_empleado || ' ' || apellido) as nombre, dui
                          from tb_empleados where id_usuario = :u and dui is not null
                        """)
                .param("u", idUsuario)
                .query((rs, n) -> new DteDetalleDTO.Responsable(rs.getString("nombre"), TIPO_DUI, rs.getString("dui").trim()))
                .optional();
    }

    public Optional<String> lugar(String departamento, String municipio, String distrito) {
        return jdbc.sql("""
                        select di.nombre as distrito, mu.nombre as municipio, de.nombre as departamento
                          from tb_cat_departamentos de
                          join tb_cat_municipios mu on mu.cod_departamento = de.cod_departamento and mu.cod_municipio = :mun
                          join tb_cat_distritos di on di.id_municipio = mu.id_municipio and di.cod_distrito = :dis
                         where de.cod_departamento = :dep
                        """)
                .param("dep", departamento).param("mun", municipio).param("dis", distrito)
                .query((rs, n) -> titulo(rs.getString("distrito")) + ", " + titulo(rs.getString("municipio")) + ", "
                        + titulo(rs.getString("departamento")))
                .optional();
    }

    private static String titulo(String texto) {
        StringBuilder r = new StringBuilder();
        for (String p : texto.trim().toLowerCase(java.util.Locale.ROOT).split("\\s+")) {
            if (!r.isEmpty()) r.append(' ');
            r.append(!r.isEmpty() && MINUSCULAS.contains(p) ? p : Character.toUpperCase(p.charAt(0)) + p.substring(1));
        }
        return r.toString();
    }

    private static String texto(ResultSet rs, String columna) throws SQLException {
        String valor = rs.getString(columna);
        return valor == null ? null : valor.trim();
    }

    private static DocumentoDteDTO documento(ResultSet rs) throws SQLException {
        return new DocumentoDteDTO(
                rs.getInt("id_dte"),
                rs.getString("tipo_dte"),
                rs.getString("numero_control"),
                rs.getString("codigo"),
                rs.getString("estado"),
                rs.getObject("fec_emi", LocalDate.class),
                rs.getObject("hor_emi", LocalTime.class),
                rs.getString("receptor_nombre"),
                rs.getBigDecimal("total_pagar"),
                rs.getObject("id_venta", Integer.class),
                rs.getObject("id_dte_relacionado", Integer.class));
    }

    private static OffsetDateTime momento(LocalDate fecha, LocalTime hora) {
        if (fecha == null || hora == null) return null;
        return LocalDateTime.of(fecha, hora).atZone(Fechas.ZONA).toOffsetDateTime().truncatedTo(ChronoUnit.SECONDS);
    }

    private static OffsetDateTime local(OffsetDateTime valor) {
        return valor == null ? null : Fechas.local(valor).truncatedTo(ChronoUnit.SECONDS);
    }

    private static List<String> textos(Array arreglo) throws SQLException {
        if (arreglo == null) return List.of();
        return Arrays.stream((Object[]) arreglo.getArray()).map(String::valueOf).toList();
    }
}

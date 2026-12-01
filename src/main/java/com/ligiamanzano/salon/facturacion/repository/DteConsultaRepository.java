package com.ligiamanzano.salon.facturacion.repository;

import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.facturacion.dto.ContingenciaAbiertaDTO;
import com.ligiamanzano.salon.facturacion.dto.DocumentoDteDTO;
import com.ligiamanzano.salon.facturacion.dto.HaciendaDTO;
import com.ligiamanzano.salon.facturacion.dto.RechazadoDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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

    private static final int HORAS_PARA_CORREGIR = 24;
    private static final int HORAS_PARA_EL_EVENTO = 24;
    private static final int HORAS_PARA_EL_LOTE = 72;
    private static final String COLUMNAS = """
            select d.id_dte, d.tipo_dte, d.numero_control, upper(d.codigo_generacion::text) as codigo, d.estado, d.fec_emi, d.hor_emi,
                   d.receptor_nombre, d.total_pagar, d.id_venta, d.id_dte_relacionado
            """;

    private final JdbcClient jdbc;

    public List<DocumentoDteDTO> delDia(LocalDate fecha) {
        return jdbc.sql(COLUMNAS + """
                          from tb_dtes d
                         where d.fec_emi = :fecha
                         order by d.fec_emi desc, d.hor_emi desc, d.id_dte desc
                        """)
                .param("fecha", fecha)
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
                         where d.estado = 'RECHAZADO'
                         order by rechazado_en desc nulls last, d.id_dte desc
                        """)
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

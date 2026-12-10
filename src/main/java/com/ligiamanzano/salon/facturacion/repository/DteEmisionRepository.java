package com.ligiamanzano.salon.facturacion.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DteEmisionRepository {

    public record Direccion(String departamento, String municipio, String distrito, String complemento) {}

    public record Emisor(int idEmisor, String nit, String nrc, String nombre, String nombreComercial, String codActividad,
                         String descActividad, String tipoEstablecimiento, Direccion direccion, String telefono, String correo,
                         String codEstableMh, String codEstable, String codPuntoVentaMh, String codPuntoVenta, String ambiente) {}

    public record Receptor(String nombre, String razonSocial, String nombreComercial, String tipoDocumento, String numDocumento,
                           String nit, String nrc, String codActividad, String descActividad, Direccion direccion,
                           String telefono, String correo) {}

    public record NuevoDte(Integer idVenta, Integer idDteRelacionado, int idEmisor, Integer idCliente, int idUsuario, String tipoDte, int version, String ambiente,
                           UUID codigoGeneracion, String numeroControl, LocalDate fecEmi, LocalTime horEmi,
                           String receptorTipoDocumento, String receptorNumDocumento, String receptorNrc, String receptorNombre,
                           String receptorCorreo, BigDecimal totalGravada, BigDecimal totalIva, BigDecimal totalPagar,
                           int tipoIngresoRenta, String json) {}

    public record Copia(int idDte, Integer idVenta, Integer idCliente, String tipoDte, String receptorTipoDocumento,
                        String receptorNumDocumento, String receptorNrc, String receptorNombre, String receptorCorreo,
                        BigDecimal totalGravada, BigDecimal totalIva, BigDecimal totalPagar, int tipoIngresoRenta, String json) {}

    private static final String DIRECCION = """
            left join tb_cat_distritos di on di.id_distrito = x.id_distrito
            left join tb_cat_municipios mu on mu.id_municipio = di.id_municipio
            """;

    private final JdbcClient jdbc;

    public Optional<Emisor> emisor() {
        return jdbc.sql("""
                        select x.*, a.descripcion as desc_actividad, mu.cod_departamento, mu.cod_municipio, di.cod_distrito
                          from tb_emisores x
                          join tb_cat_actividades a on a.cod_actividad = x.cod_actividad
                        """ + DIRECCION + """
                         where x.activo
                         order by x.id_emisor
                         limit 1
                        """)
                .query((rs, n) -> new Emisor(rs.getInt("id_emisor"), rs.getString("nit"), rs.getString("nrc"), rs.getString("nombre"),
                        rs.getString("nombre_comercial"), rs.getString("cod_actividad"), rs.getString("desc_actividad"),
                        rs.getString("tipo_establecimiento").trim(), direccion(rs), rs.getString("telefono"), rs.getString("correo"),
                        texto(rs, "cod_estable_mh"), texto(rs, "cod_estable"), texto(rs, "cod_punto_venta_mh"), texto(rs, "cod_punto_venta"),
                        rs.getString("ambiente").trim()))
                .optional();
    }

    public Optional<Receptor> receptor(int idCliente) {
        return jdbc.sql("""
                        select x.*, a.descripcion as desc_actividad, mu.cod_departamento, mu.cod_municipio, di.cod_distrito
                          from tb_clientes x
                          left join tb_cat_actividades a on a.cod_actividad = x.cod_actividad
                        """ + DIRECCION + """
                         where x.id_cliente = :id
                        """)
                .param("id", idCliente)
                .query((rs, n) -> new Receptor(
                        rs.getString("apellido") == null ? rs.getString("nombre") : rs.getString("nombre") + " " + rs.getString("apellido"),
                        rs.getString("razon_social"), rs.getString("nombre_comercial"), texto(rs, "tipo_documento"), rs.getString("num_documento"),
                        rs.getString("nit"), rs.getString("nrc"), rs.getString("cod_actividad"), rs.getString("desc_actividad"),
                        rs.getObject("id_distrito") == null || rs.getString("complemento") == null ? null : direccion(rs),
                        rs.getString("telefono"), rs.getString("correo")))
                .optional();
    }

    public Copia copia(int idDte) {
        return jdbc.sql("""
                        select id_dte, id_venta, id_cliente, tipo_dte, receptor_tipo_documento, receptor_num_documento, receptor_nrc,
                               receptor_nombre, receptor_correo, total_gravada, total_iva, total_pagar, tipo_ingreso_renta,
                               json_dte::text as json
                          from tb_dtes where id_dte = :id
                        """)
                .param("id", idDte)
                .query((rs, n) -> new Copia(rs.getInt("id_dte"), rs.getObject("id_venta", Integer.class),
                        rs.getObject("id_cliente", Integer.class), rs.getString("tipo_dte"), texto(rs, "receptor_tipo_documento"),
                        rs.getString("receptor_num_documento"), rs.getString("receptor_nrc"), rs.getString("receptor_nombre"),
                        rs.getString("receptor_correo"), rs.getBigDecimal("total_gravada"), rs.getBigDecimal("total_iva"),
                        rs.getBigDecimal("total_pagar"), rs.getInt("tipo_ingreso_renta"), rs.getString("json")))
                .single();
    }

    public int insertar(NuevoDte d) {
        return jdbc.sql("""
                        insert into tb_dtes (id_venta, id_dte_relacionado, id_emisor, id_cliente, id_usuario, tipo_dte, version, ambiente, codigo_generacion,
                                             numero_control, fec_emi, hor_emi, receptor_tipo_documento, receptor_num_documento,
                                             receptor_nrc, receptor_nombre, receptor_correo, total_gravada, total_iva, total_pagar,
                                             tipo_ingreso_renta, json_dte, estado)
                        values (:venta, :relacionado, :emisor, :cliente, :usuario, :tipo, :version, :ambiente, :codigo, :numero, :fecEmi, :horEmi,
                                :recTipo, :recNum, :recNrc, :recNombre, :recCorreo, :gravada, :iva, :pagar, :ingreso,
                                cast(:json as jsonb), 'PENDIENTE')
                        returning id_dte
                        """)
                .param("venta", d.idVenta()).param("relacionado", d.idDteRelacionado()).param("emisor", d.idEmisor()).param("cliente", d.idCliente()).param("usuario", d.idUsuario())
                .param("tipo", d.tipoDte()).param("version", d.version()).param("ambiente", d.ambiente())
                .param("codigo", d.codigoGeneracion()).param("numero", d.numeroControl())
                .param("fecEmi", d.fecEmi()).param("horEmi", d.horEmi())
                .param("recTipo", d.receptorTipoDocumento()).param("recNum", d.receptorNumDocumento()).param("recNrc", d.receptorNrc())
                .param("recNombre", d.receptorNombre()).param("recCorreo", d.receptorCorreo())
                .param("gravada", d.totalGravada()).param("iva", d.totalIva()).param("pagar", d.totalPagar())
                .param("ingreso", d.tipoIngresoRenta()).param("json", d.json())
                .query(Integer.class)
                .single();
    }

    private static Direccion direccion(ResultSet rs) throws SQLException {
        return new Direccion(texto(rs, "cod_departamento"), texto(rs, "cod_municipio"), texto(rs, "cod_distrito"), rs.getString("complemento"));
    }

    private static String texto(ResultSet rs, String columna) throws SQLException {
        String valor = rs.getString(columna);
        return valor == null ? null : valor.trim();
    }
}

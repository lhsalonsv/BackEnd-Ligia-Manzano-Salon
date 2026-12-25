package com.ligiamanzano.salon.ventas.repository;

import com.ligiamanzano.salon.common.util.Documentos;
import com.ligiamanzano.salon.common.util.Texto;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class VentaConsultaRepository {

    public record Producto(String nombre, String codigo, BigDecimal precio, short codUnidadMedida, BigDecimal comisionFija, int idMarca, boolean activo) {}

    public record Servicio(String nombre, String codigo, BigDecimal precio, boolean precioDesde, int idEspecialidad, boolean activo) {}

    public record Empleada(String nombre, boolean trabaja, boolean recibeComision) {}

    public record Cliente(String nombre, List<String> faltanParaCredito, boolean activo, String documentoInvalido) {}

    private final JdbcClient jdbc;

    public Optional<Producto> producto(int idProducto) {
        return jdbc.sql("select nombre_producto, codigo, precio_venta, cod_unidad_medida, comision_fija, id_marca, activo from tb_productos where id_producto = :id")
                .param("id", idProducto)
                .query((rs, n) -> new Producto(rs.getString("nombre_producto"), rs.getString("codigo"), rs.getBigDecimal("precio_venta"),
                        rs.getShort("cod_unidad_medida"), rs.getBigDecimal("comision_fija"), rs.getInt("id_marca"), rs.getBoolean("activo")))
                .optional();
    }

    public Optional<Servicio> servicio(int idServicio) {
        return jdbc.sql("select nombre_servicio, codigo, precio, precio_desde, id_especialidad, activo from tb_servicios where id_servicio = :id")
                .param("id", idServicio)
                .query((rs, n) -> new Servicio(rs.getString("nombre_servicio"), rs.getString("codigo"), rs.getBigDecimal("precio"),
                        rs.getBoolean("precio_desde"), rs.getInt("id_especialidad"), rs.getBoolean("activo")))
                .optional();
    }

    public Optional<Empleada> empleada(int idEmpleado) {
        return jdbc.sql("""
                        select nombre_empleado, activo and fecha_baja is null as trabaja, recibe_comision
                          from tb_empleados where id_empleado = :id
                        """)
                .param("id", idEmpleado)
                .query((rs, n) -> new Empleada(rs.getString("nombre_empleado"), rs.getBoolean("trabaja"), rs.getBoolean("recibe_comision")))
                .optional();
    }

    public Optional<Cliente> cliente(int idCliente) {
        return jdbc.sql("""
                        select nombre, activo, tipo_documento, num_documento, nit,
                               coalesce(trim(razon_social), '') = '' as sin_razon_social,
                               coalesce(trim(nit), '') = '' as sin_nit,
                               coalesce(trim(nrc), '') = '' as sin_nrc,
                               cod_actividad is null as sin_actividad,
                               id_distrito is null as sin_distrito,
                               coalesce(trim(complemento), '') = '' as sin_direccion
                          from tb_clientes where id_cliente = :id
                        """)
                .param("id", idCliente)
                .query((rs, n) -> {
                    List<String> faltan = new ArrayList<>();
                    if (rs.getBoolean("sin_razon_social")) faltan.add("razón social");
                    if (rs.getBoolean("sin_nit")) faltan.add("NIT");
                    if (rs.getBoolean("sin_nrc")) faltan.add("NRC");
                    if (rs.getBoolean("sin_actividad")) faltan.add("actividad económica");
                    if (rs.getBoolean("sin_distrito")) faltan.add("distrito");
                    if (rs.getBoolean("sin_direccion")) faltan.add("dirección");
                    String dui = rs.getString("num_documento");
                    String nit = rs.getString("nit");
                    String invalido = dui != null && "13".equals(Texto.limpio(rs.getString("tipo_documento"))) && !Documentos.duiValido(dui.trim())
                            ? "DUI " + dui.trim()
                            : nit != null && !Documentos.nitHomologadoValido(nit.trim()) ? "NIT " + nit.trim() : null;
                    return new Cliente(rs.getString("nombre"), faltan, rs.getBoolean("activo"), invalido);
                })
                .optional();
    }

    public int existencia(int idProducto) {
        return jdbc.sql("select coalesce(sum(cantidad_disponible), 0) from tb_lotes where id_producto = :id")
                .param("id", idProducto)
                .query(Integer.class)
                .single();
    }
}

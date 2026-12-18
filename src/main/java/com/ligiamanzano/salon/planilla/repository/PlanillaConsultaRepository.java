package com.ligiamanzano.salon.planilla.repository;

import com.ligiamanzano.salon.planilla.service.CalculoDescuentosLey.Ajuste;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class PlanillaConsultaRepository {

    private static final String COMISIONES = """
            select c.id_comision, c.id_empleado, c.tipo, c.motivo, c.base_sin_iva, c.porcentaje, c.monto, c.fecha,
                   dv.descripcion, dv.cantidad
              from tb_comisiones c
              join tb_detalle_ventas dv on dv.id_detalle_venta = c.id_detalle_venta
            """;

    private final JdbcClient jdbc;

    public record Empleado(int idEmpleado, String nombre, String puesto, BigDecimal sueldoBaseMensual, LocalDate fechaIngreso,
                           LocalDate fechaBaja, String afpAdministradora, String numeroIsss) {}

    public record Planilla(int idPlanilla, LocalDate inicio, LocalDate fin, String estado, String cerradaPor, Instant cerradaEn,
                           boolean contabilizada) {

        public boolean cerrada() {
            return "CERRADA".equals(estado);
        }
    }

    public record Comision(int idComision, int idEmpleado, String tipo, String motivo, BigDecimal baseSinIva, BigDecimal porcentaje,
                           BigDecimal monto, Instant fecha, String descripcion, int cantidad) {}

    public record Detalle(int idEmpleado, int diasTrabajados, BigDecimal salario, BigDecimal vacacion, BigDecimal comisiones,
                          BigDecimal devengado, BigDecimal isss, BigDecimal afp, String afpAdministradora, BigDecimal renta,
                          boolean rentaManual, BigDecimal otrosDescuentos, BigDecimal liquido) {}

    public record Pagada(int idEmpleado, int diasComputados, BigDecimal salarioBaseMensual, BigDecimal factor, BigDecimal monto,
                         LocalDate fechaPago) {}

    public List<Empleado> empleados() {
        return empleados("where activo or fecha_baja is not null");
    }

    public List<Empleado> empleadosTodos() {
        return empleados("");
    }

    private List<Empleado> empleados(String filtro) {
        return jdbc.sql("""
                        select id_empleado, nombre_empleado || ' ' || apellido as nombre, puesto, sueldo_base_mensual,
                               fecha_ingreso, fecha_baja, afp_administradora, numero_isss
                          from tb_empleados
                        """ + filtro)
                .query((rs, n) -> new Empleado(rs.getInt("id_empleado"), rs.getString("nombre"), rs.getString("puesto"),
                        rs.getBigDecimal("sueldo_base_mensual"), rs.getObject("fecha_ingreso", LocalDate.class),
                        rs.getObject("fecha_baja", LocalDate.class), rs.getString("afp_administradora"), rs.getString("numero_isss")))
                .list();
    }

    public Optional<Planilla> planilla(LocalDate inicio) {
        return jdbc.sql("""
                        select p.id_planilla, p.periodo_inicio, p.periodo_fin, p.estado, u.nombre_completo, p.cerrada_en,
                               fn_contabilizado('PLANILLA', p.id_planilla) as contabilizada
                          from tb_planillas p
                          left join tb_usuarios u on u.id_usuario = p.cerrada_por
                         where p.periodo_inicio = :inicio
                        """)
                .param("inicio", inicio)
                .query((rs, n) -> planilla(rs))
                .optional();
    }

    public int crearAbierta(LocalDate inicio, LocalDate fin) {
        jdbc.sql("""
                        insert into tb_planillas (periodo_inicio, periodo_fin)
                        values (:inicio, :fin)
                        on conflict (periodo_inicio, periodo_fin) do nothing
                        """)
                .param("inicio", inicio)
                .param("fin", fin)
                .update();
        //Bloquea la fila hasta el commit para que dos personas no cierren la misma quincena a la vez
        return jdbc.sql("select id_planilla from tb_planillas where periodo_inicio = :inicio for update")
                .param("inicio", inicio)
                .query(Integer.class)
                .single();
    }

    public Optional<LocalDate> ultimaCerrada() {
        return jdbc.sql("select max(periodo_fin) from tb_planillas where estado = 'CERRADA'")
                .query((rs, n) -> rs.getObject(1, LocalDate.class))
                .optional()
                .filter(Objects::nonNull);
    }

    public Optional<LocalDate> inicioUltimaCerrada() {
        return jdbc.sql("select max(periodo_inicio) from tb_planillas where estado = 'CERRADA'")
                .query((rs, n) -> rs.getObject(1, LocalDate.class))
                .optional()
                .filter(Objects::nonNull);
    }

    public List<Comision> comisionesPendientes(LocalDate inicio, LocalDate fin, boolean conAtrasadas) {
        return jdbc.sql(COMISIONES + """
                         where c.id_planilla is null
                           and (c.fecha at time zone 'America/El_Salvador')::date <= :fin
                           and (:atrasadas or (c.fecha at time zone 'America/El_Salvador')::date >= :inicio)
                         order by c.fecha desc, c.id_comision desc
                        """)
                .param("inicio", inicio)
                .param("fin", fin)
                .param("atrasadas", conAtrasadas)
                .query((rs, n) -> comision(rs))
                .list();
    }

    public List<Comision> comisionesDe(int idPlanilla) {
        return jdbc.sql(COMISIONES + " where c.id_planilla = :id order by c.fecha desc, c.id_comision desc")
                .param("id", idPlanilla)
                .query((rs, n) -> comision(rs))
                .list();
    }

    public List<Detalle> detalle(int idPlanilla) {
        return jdbc.sql("select * from tb_detalle_planillas where id_planilla = :id")
                .param("id", idPlanilla)
                .query((rs, n) -> new Detalle(rs.getInt("id_empleado"), rs.getInt("dias_trabajados"), rs.getBigDecimal("salario"),
                        rs.getBigDecimal("vacacion"), rs.getBigDecimal("comisiones"), rs.getBigDecimal("devengado"),
                        rs.getBigDecimal("isss"), rs.getBigDecimal("afp"), rs.getString("afp_administradora"),
                        rs.getBigDecimal("renta"), rs.getBoolean("renta_manual"), rs.getBigDecimal("otros_descuentos"),
                        rs.getBigDecimal("liquido")))
                .list();
    }

    public Map<Integer, Ajuste> ajustes(int idPlanilla) {
        Map<Integer, Ajuste> ajustes = new LinkedHashMap<>();
        jdbc.sql("select * from tb_planilla_ajustes where id_planilla = :id")
                .param("id", idPlanilla)
                .query(rs -> {
                    ajustes.put(rs.getInt("id_empleado"), new Ajuste(rs.getObject("dias_trabajados", Integer.class),
                            rs.getBoolean("con_vacacion"), rs.getBigDecimal("otros_descuentos"), rs.getBigDecimal("renta"),
                            rs.getString("motivo")));
                });
        return ajustes;
    }

    public void guardarAjuste(int idPlanilla, int idEmpleado, Ajuste a, int idUsuario) {
        jdbc.sql("""
                        insert into tb_planilla_ajustes (id_planilla, id_empleado, dias_trabajados, con_vacacion, otros_descuentos,
                                                         renta, motivo, id_usuario)
                        values (:planilla, :empleado, :dias, :vacacion, :otros, :renta, :motivo, :usuario)
                        on conflict (id_planilla, id_empleado) do update
                           set dias_trabajados = excluded.dias_trabajados, con_vacacion = excluded.con_vacacion,
                               otros_descuentos = excluded.otros_descuentos, renta = excluded.renta, motivo = excluded.motivo,
                               id_usuario = excluded.id_usuario, actualizado_en = now()
                        """)
                .param("planilla", idPlanilla)
                .param("empleado", idEmpleado)
                .param("dias", a.diasTrabajados() == null ? null : a.diasTrabajados().shortValue())
                .param("vacacion", a.conVacacion())
                .param("otros", a.otrosDescuentos())
                .param("renta", a.renta())
                .param("motivo", a.motivo())
                .param("usuario", idUsuario)
                .update();
    }

    public void borrarAjuste(int idPlanilla, int idEmpleado) {
        jdbc.sql("delete from tb_planilla_ajustes where id_planilla = :planilla and id_empleado = :empleado")
                .param("planilla", idPlanilla)
                .param("empleado", idEmpleado)
                .update();
    }

    public void insertarDetalle(int idPlanilla, int idEmpleado, Detalle d, String motivoAjuste) {
        jdbc.sql("""
                        insert into tb_detalle_planillas (id_planilla, id_empleado, dias_trabajados, salario, vacacion, comisiones,
                               devengado, isss, afp, afp_administradora, renta, renta_manual, otros_descuentos, liquido, motivo_ajuste)
                        values (:planilla, :empleado, :dias, :salario, :vacacion, :comisiones, :devengado, :isss, :afp, :administradora,
                                :renta, :manual, :otros, :liquido, :motivo)
                        """)
                .param("planilla", idPlanilla)
                .param("empleado", idEmpleado)
                .param("dias", (short) d.diasTrabajados())
                .param("salario", d.salario())
                .param("vacacion", d.vacacion())
                .param("comisiones", d.comisiones())
                .param("devengado", d.devengado())
                .param("isss", d.isss())
                .param("afp", d.afp())
                .param("administradora", d.afpAdministradora())
                .param("renta", d.renta())
                .param("manual", d.rentaManual())
                .param("otros", d.otrosDescuentos())
                .param("liquido", d.liquido())
                .param("motivo", motivoAjuste)
                .update();
    }

    public void marcarComisiones(int idPlanilla, Collection<Integer> ids) {
        if (ids.isEmpty()) return;
        jdbc.sql("update tb_comisiones set id_planilla = :planilla where id_comision in (:ids)")
                .param("planilla", idPlanilla)
                .param("ids", ids)
                .update();
    }

    public void cerrar(int idPlanilla, BigDecimal devengado, BigDecimal liquido, int idUsuario) {
        jdbc.sql("""
                        update tb_planillas
                           set estado = 'CERRADA', total_devengado = :devengado, total_liquido = :liquido,
                               cerrada_por = :usuario, cerrada_en = now()
                         where id_planilla = :id
                        """)
                .param("id", idPlanilla)
                .param("devengado", devengado)
                .param("liquido", liquido)
                .param("usuario", idUsuario)
                .update();
    }

    public void reabrir(int idPlanilla) {
        //Primero se pasa a ABIERTA: la base no deja tocar el detalle ni las comisiones de una planilla cerrada
        jdbc.sql("""
                        update tb_planillas
                           set estado = 'ABIERTA', total_devengado = null, total_liquido = null, cerrada_por = null, cerrada_en = null
                         where id_planilla = :id
                        """)
                .param("id", idPlanilla)
                .update();
        jdbc.sql("update tb_comisiones set id_planilla = null where id_planilla = :id").param("id", idPlanilla).update();
        jdbc.sql("delete from tb_detalle_planillas where id_planilla = :id").param("id", idPlanilla).update();
    }

    public long facturasRechazadas(LocalDate inicio, LocalDate fin) {
        return jdbc.sql("select count(*) from tb_dtes where estado = 'RECHAZADO' and fec_emi between :inicio and :fin")
                .param("inicio", inicio)
                .param("fin", fin)
                .query(Long.class)
                .single();
    }

    public Optional<LocalDate> cajaAbierta(LocalDate inicio, LocalDate fin) {
        return jdbc.sql("select min(fecha) from tb_cajas where estado = 'ABIERTA' and fecha between :inicio and :fin")
                .param("inicio", inicio)
                .param("fin", fin)
                .query((rs, n) -> rs.getObject(1, LocalDate.class))
                .optional()
                .filter(Objects::nonNull);
    }

    public List<Pagada> pagadas(String tipo, int anio) {
        return jdbc.sql("""
                        select id_empleado, dias_computados, salario_base_mensual, factor, monto, fecha_pago
                          from tb_prestaciones
                         where tipo = :tipo and anio = :anio and estado = 'PAGADA'
                        """)
                .param("tipo", tipo)
                .param("anio", (short) anio)
                .query((rs, n) -> new Pagada(rs.getInt("id_empleado"), rs.getInt("dias_computados"),
                        rs.getBigDecimal("salario_base_mensual"), rs.getBigDecimal("factor"), rs.getBigDecimal("monto"),
                        rs.getObject("fecha_pago", LocalDate.class)))
                .list();
    }

    public void bloquearPrestacion(String tipo, int anio) {
        //Candado de PostgreSQL que se suelta con el commit: evita pagar dos veces el mismo aguinaldo o Quincena 25
        jdbc.sql("select pg_advisory_xact_lock(hashtext(:clave))").param("clave", "prestacion/" + tipo + "/" + anio)
                .query((rs, n) -> null).optional();
    }

    public void insertarPrestacion(int idEmpleado, String tipo, int anio, LocalDate desde, LocalDate hasta, int dias, BigDecimal sueldo,
                                   BigDecimal factor, BigDecimal monto, boolean exentoRenta, LocalDate fechaPago, int idUsuario) {
        jdbc.sql("""
                        insert into tb_prestaciones (id_empleado, tipo, anio, periodo_desde, periodo_hasta, dias_computados,
                               salario_base_mensual, factor, monto, exento_isss_afp, exento_renta, fecha_pago, estado, id_usuario)
                        values (:empleado, :tipo, :anio, :desde, :hasta, :dias, :sueldo, :factor, :monto, true, :exento, :fecha, 'PAGADA', :usuario)
                        """)
                .param("empleado", idEmpleado)
                .param("tipo", tipo)
                .param("anio", (short) anio)
                .param("desde", desde)
                .param("hasta", hasta)
                .param("dias", (short) dias)
                .param("sueldo", sueldo)
                .param("factor", factor)
                .param("monto", monto)
                .param("exento", exentoRenta)
                .param("fecha", fechaPago)
                .param("usuario", idUsuario)
                .update();
    }

    private static Planilla planilla(ResultSet rs) throws SQLException {
        Timestamp cerrada = rs.getTimestamp("cerrada_en");
        return new Planilla(rs.getInt("id_planilla"), rs.getObject("periodo_inicio", LocalDate.class),
                rs.getObject("periodo_fin", LocalDate.class), rs.getString("estado"), rs.getString("nombre_completo"),
                cerrada == null ? null : cerrada.toInstant(), rs.getBoolean("contabilizada"));
    }

    private static Comision comision(ResultSet rs) throws SQLException {
        return new Comision(rs.getInt("id_comision"), rs.getInt("id_empleado"), rs.getString("tipo"), rs.getString("motivo"),
                rs.getBigDecimal("base_sin_iva"), rs.getBigDecimal("porcentaje"), rs.getBigDecimal("monto"),
                rs.getTimestamp("fecha").toInstant(), rs.getString("descripcion"), rs.getInt("cantidad"));
    }
}

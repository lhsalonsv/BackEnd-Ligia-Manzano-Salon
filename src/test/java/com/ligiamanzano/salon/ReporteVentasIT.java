package com.ligiamanzano.salon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReporteVentasIT {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    String sufijo;
    int idUsuario;
    int idCaja;
    short efectivo;
    short tarjeta;
    int ana;
    int bea;
    int tinte;
    int manicure;
    int shampoo;

    int insertar(String sql, Object... pares) {
        JdbcClient.StatementSpec s = jdbc.sql(sql);
        for (int i = 0; i < pares.length; i += 2) s = s.param((String) pares[i], pares[i + 1]);
        return s.query(Integer.class).single();
    }

    @BeforeEach
    void preparar() {
        sufijo = String.valueOf(System.nanoTime() % 100000);
        jdbc.sql("update tb_horarios set abierto = true, hora_abre = time '08:00', hora_cierra = time '18:00' where dia_semana between 1 and 6").update();
        jdbc.sql("update tb_horarios set abierto = false, hora_abre = null, hora_cierra = null where dia_semana = 7").update();
        jdbc.sql("update tb_cajas set estado = 'CERRADA', cerrada_en = now() where estado = 'ABIERTA'").update();
        idUsuario = insertar("""
                insert into tb_usuarios (nombre_usuario, nombre_completo, contrasena_hash, id_rol, activo)
                values (:n, 'Prueba Reportes', 'sin-clave', 1, true) returning id_usuario
                """, "n", "prueba.rep" + sufijo);
        idCaja = insertar("insert into tb_cajas (id_usuario_apertura, fondo_inicial) values (:u, 0) returning id_caja", "u", idUsuario);
        efectivo = jdbc.sql("select id_forma_pago from tb_formas_pago where cod_forma_pago_mh = '01' limit 1").query(Short.class).single();
        tarjeta = jdbc.sql("select id_forma_pago from tb_formas_pago where cod_forma_pago_mh = '02' limit 1").query(Short.class).single();
        int esp = insertar("insert into tb_especialidades (nombre_especialidad) values (:n) returning id_especialidad", "n", "Rep " + sufijo);
        tinte = insertar("insert into tb_servicios (nombre_servicio, id_especialidad, precio) values (:n, :e, 35) returning id_servicio",
                "n", "Tinte rep " + sufijo, "e", esp);
        manicure = insertar("insert into tb_servicios (nombre_servicio, id_especialidad, precio) values (:n, :e, 20) returning id_servicio",
                "n", "Manicure rep " + sufijo, "e", esp);
        int marca = insertar("insert into tb_marcas (nombre_marca) values (:n) returning id_marca", "n", "Marca rep " + sufijo);
        int cat = insertar("insert into tb_categorias (nombre_categoria) values (:n) returning id_categoria", "n", "Cat rep " + sufijo);
        shampoo = insertar("""
                insert into tb_productos (codigo, nombre_producto, id_marca, id_categoria, cod_unidad_medida, precio_venta, comision_fija)
                values (:c, :n, :m, :k, 59, 10.00, 1.00) returning id_producto
                """, "c", "REP-" + sufijo, "n", "Shampoo rep " + sufijo, "m", marca, "k", cat);
        ana = empleada("Ana");
        bea = empleada("Bea");

        int v1 = venta("2099-04-02T10:00:00-06:00", "55.00", "COBRADA");
        linea(v1, tinte, null, ana, 1, "30.97", "4.03", null);
        linea(v1, null, shampoo, bea, 2, "17.70", "2.30", "12.00");
        pago(v1, efectivo, "55.00", null);
        int v2 = venta("2099-04-02T15:00:00-06:00", "20.00", "COBRADA");
        linea(v2, manicure, null, bea, 1, "17.70", "2.30", null);
        pago(v2, tarjeta, "20.00", "004512");
        int v3 = venta("2099-04-06T09:00:00-06:00", "35.00", "COBRADA");
        linea(v3, tinte, null, ana, 1, "30.97", "4.03", null);
        pago(v3, efectivo, "35.00", null);
        int anulada = venta("2099-04-06T11:00:00-06:00", "35.00", "ANULADA");
        linea(anulada, tinte, null, ana, 1, "30.97", "4.03", null);
        pago(anulada, efectivo, "35.00", null);
        jdbc.sql("""
                insert into tb_reembolsos (id_venta, id_forma_pago, monto, id_caja, id_usuario, motivo, creado_en)
                values (:v, :f, 35.00, :c, :u, 'Prueba', timestamptz '2099-04-06T12:00:00-06:00')
                """).param("v", anulada).param("f", efectivo).param("c", idCaja).param("u", idUsuario).update();
        int marzo = venta("2099-03-02T10:00:00-06:00", "20.00", "COBRADA");
        linea(marzo, manicure, null, bea, 1, "17.70", "2.30", null);
        int mayo = venta("2099-05-04T10:00:00-06:00", "35.00", "COBRADA");
        linea(mayo, tinte, null, ana, 1, "30.97", "4.03", null);
    }

    int empleada(String nombre) {
        return insertar("""
                insert into tb_empleados (nombre_empleado, apellido, puesto, fecha_ingreso, sueldo_base_mensual)
                values (:n, 'Rep', 'Estilista', date '2026-01-01', 400) returning id_empleado
                """, "n", nombre + " " + sufijo);
    }

    int venta(String cuando, String total, String estado) {
        return jdbc.sql("""
                        insert into tb_ventas (id_caja, id_usuario, fecha_hora, subtotal_sin_iva, iva, total, estado, anulada_en, id_usuario_anula, motivo_anulacion)
                        values (:c, :u, cast(:f as timestamptz), 0, 0, cast(:t as numeric), :e,
                                case when :e = 'ANULADA' then now() end, case when :e = 'ANULADA' then :u end,
                                case when :e = 'ANULADA' then 'Prueba' end)
                        returning id_venta
                        """)
                .param("c", idCaja).param("u", idUsuario).param("f", cuando).param("t", total).param("e", estado)
                .query(Integer.class).single();
    }

    void linea(int idVenta, Integer idServicio, Integer idProducto, int idEmpleado, int cantidad, String subtotal, String iva, String costo) {
        jdbc.sql("""
                insert into tb_detalle_ventas (id_venta, id_servicio, id_producto, id_empleado, descripcion, cod_unidad_medida,
                                               cantidad, precio_unitario, subtotal_sin_iva, iva, costo_peps)
                values (:v, :s, :p, :e, 'Prueba', :u, :c, 0, cast(:sub as numeric), cast(:iva as numeric), cast(:costo as numeric))
                """).param("v", idVenta).param("s", idServicio).param("p", idProducto).param("e", idEmpleado)
                .param("u", idProducto == null ? 99 : 59).param("c", cantidad).param("sub", subtotal).param("iva", iva)
                .param("costo", costo).update();
    }

    void pago(int idVenta, short forma, String monto, String referencia) {
        jdbc.sql("insert into tb_pagos (id_venta, id_forma_pago, monto, referencia) values (:v, :f, cast(:m as numeric), :r)")
                .param("v", idVenta).param("f", forma).param("m", monto).param("r", referencia).update();
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void elResumenDelMes() throws Exception {
        String ana = "$.porPersona[?(@.idEmpleado == " + this.ana + ")]";
        String bea = "$.porPersona[?(@.idEmpleado == " + this.bea + ")]";
        mvc.perform(get("/api/reportes/ventas").param("desde", "2099-04-01").param("hasta", "2099-04-30"))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desde").value("2099-04-01"))
                .andExpect(jsonPath("$.servicios").value(90.00))
                .andExpect(jsonPath("$.productos").value(20.00))
                .andExpect(jsonPath("$.reembolsos").value(35.00))
                .andExpect(jsonPath("$.ventas").value(75.00))
                .andExpect(jsonPath("$.gananciaProductos").value(5.70))
                .andExpect(jsonPath("$.numeroVentas").value(3))
                .andExpect(jsonPath("$.ticketPromedio").value(36.67))
                .andExpect(jsonPath("$.comparacion.desde").value("2099-03-01"))
                .andExpect(jsonPath("$.comparacion.hasta").value("2099-03-30"))
                .andExpect(jsonPath("$.comparacion.ventas").value(20.00))
                .andExpect(jsonPath("$.porDia", hasSize(30)))
                .andExpect(jsonPath("$.porDia[1].fecha").value("2099-04-02"))
                .andExpect(jsonPath("$.porDia[1].total").value(75.00))
                .andExpect(jsonPath("$.porDia[1].abierto").value(true))
                .andExpect(jsonPath("$.porDia[4].fecha").value("2099-04-05"))
                .andExpect(jsonPath("$.porDia[4].abierto").value(false))
                .andExpect(jsonPath("$.porDia[4].total").value(0.00))
                .andExpect(jsonPath("$.porDia[5].total").value(35.00))
                .andExpect(jsonPath("$.formasPago[0].idFormaPago").value((int) efectivo))
                .andExpect(jsonPath("$.formasPago[0].monto").value(90.00))
                .andExpect(jsonPath("$.formasPago[1].monto").value(20.00))
                .andExpect(jsonPath("$.porPersona[0].idEmpleado").value(this.ana))
                .andExpect(jsonPath(ana + ".servicios").value(contains(2)))
                .andExpect(jsonPath(ana + ".montoServicios").value(contains(70.00)))
                .andExpect(jsonPath(ana + ".productos").value(contains(0)))
                .andExpect(jsonPath(bea + ".servicios").value(contains(1)))
                .andExpect(jsonPath(bea + ".montoServicios").value(contains(20.00)))
                .andExpect(jsonPath(bea + ".productos").value(contains(2)))
                .andExpect(jsonPath(bea + ".montoProductos").value(contains(20.00)))
                .andExpect(jsonPath("$.masVendidos.servicios[0].id").value(tinte))
                .andExpect(jsonPath("$.masVendidos.servicios[0].veces").value(2))
                .andExpect(jsonPath("$.masVendidos.servicios[0].monto").value(70.00))
                .andExpect(jsonPath("$.masVendidos.servicios[1].id").value(manicure))
                .andExpect(jsonPath("$.masVendidos.productos[0].id").value(shampoo))
                .andExpect(jsonPath("$.masVendidos.productos[0].veces").value(2));
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    void sinVentasTodoEnCero() throws Exception {
        mvc.perform(get("/api/reportes/ventas").param("desde", "2099-08-01").param("hasta", "2099-08-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ventas").value(0.00))
                .andExpect(jsonPath("$.numeroVentas").value(0))
                .andExpect(jsonPath("$.ticketPromedio").value(0.00))
                .andExpect(jsonPath("$.porDia", hasSize(3)))
                .andExpect(jsonPath("$.formasPago", hasSize(0)))
                .andExpect(jsonPath("$.masVendidos.servicios", hasSize(0)));
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void lasFechasDelReporte() throws Exception {
        mvc.perform(get("/api/reportes/ventas").param("desde", "2099-04-30").param("hasta", "2099-04-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.hasta").value("Tiene que ser igual o después de la fecha inicial."));
        mvc.perform(get("/api/reportes/ventas").param("desde", "2098-01-01").param("hasta", "2099-01-02"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.hasta").value("El rango no puede pasar de 366 días."));
        mvc.perform(get("/api/reportes/ventas").param("desde", "2099-02-30").param("hasta", "2099-03-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.desde").exists());
        mvc.perform(get("/api/reportes/ventas").param("desde", "2099-03-31").param("hasta", "2099-03-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comparacion.desde").value("2099-02-28"));
    }

    @Test
    @WithMockUser(roles = "RECEPCIONISTA")
    void recepcionNoVeReportes() throws Exception {
        mvc.perform(get("/api/reportes/ventas").param("desde", "2099-04-01").param("hasta", "2099-04-30"))
                .andExpect(status().isForbidden());
    }
}

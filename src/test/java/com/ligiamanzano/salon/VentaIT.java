package com.ligiamanzano.salon;

import com.jayway.jsonpath.JsonPath;
import com.ligiamanzano.salon.security.Rol;
import com.ligiamanzano.salon.security.UsuarioAutenticado;
import com.ligiamanzano.salon.usuarios.entity.UsuarioEntity;
import com.ligiamanzano.salon.usuarios.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VentaIT {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired EntityManager em;

    String sufijo;
    Authentication sesion;
    int idCaja;
    short efectivo;
    short tarjeta;
    int corte;
    int keratina;
    int idProducto;
    int idLote;
    int karla;
    int ligia;
    int baja;
    int conNit;
    int sinNit;
    int idCita;
    int idCancelada;

    int insertar(String sql, Object... pares) {
        JdbcClient.StatementSpec s = jdbc.sql(sql);
        for (int i = 0; i < pares.length; i += 2) s = s.param((String) pares[i], pares[i + 1]);
        return s.query(Integer.class).single();
    }

    @BeforeEach
    void preparar() {
        sufijo = String.valueOf(System.nanoTime() % 100000);
        jdbc.sql("update tb_cajas set estado = 'CERRADA', cerrada_en = now() where estado = 'ABIERTA'").update();
        jdbc.sql("update tb_parametros set valor = '10' where clave = 'COMISION_SERVICIO_PCT'").update();
        UsuarioEntity u = new UsuarioEntity();
        u.setNombreUsuario("prueba.pos" + sufijo);
        u.setNombreCompleto("Prueba POS");
        u.setContrasenaHash("sin-clave");
        u.setIdRol(Rol.RECEPCIONISTA.getId());
        u.setActivo(true);
        u = usuarios.save(u);
        sesion = UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(u.getIdUsuario(), u.getNombreUsuario(), u.getNombreCompleto(), Rol.RECEPCIONISTA, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA")));
        idCaja = insertar("insert into tb_cajas (id_usuario_apertura, fondo_inicial) values (:u, 50.00) returning id_caja", "u", u.getIdUsuario());
        efectivo = jdbc.sql("select id_forma_pago from tb_formas_pago where cod_forma_pago_mh = '01' limit 1").query(Short.class).single();
        tarjeta = jdbc.sql("select id_forma_pago from tb_formas_pago where cod_forma_pago_mh = '02' limit 1").query(Short.class).single();
        jdbc.sql("update tb_formas_pago set activo = true where id_forma_pago in (:f)").param("f", List.of(efectivo, tarjeta)).update();

        int esp = insertar("insert into tb_especialidades (nombre_especialidad) values (:n) returning id_especialidad", "n", "POS prueba " + sufijo);
        corte = insertar("insert into tb_servicios (nombre_servicio, id_especialidad, precio) values (:n, :e, 35.00) returning id_servicio",
                "n", "Corte POS " + sufijo, "e", esp);
        keratina = insertar("insert into tb_servicios (nombre_servicio, id_especialidad, precio, precio_desde) values (:n, :e, 60.00, true) returning id_servicio",
                "n", "Keratina POS " + sufijo, "e", esp);
        int marca = insertar("insert into tb_marcas (nombre_marca) values (:n) returning id_marca", "n", "Marca POS " + sufijo);
        int categoria = insertar("insert into tb_categorias (nombre_categoria) values (:n) returning id_categoria", "n", "Cat POS " + sufijo);
        idProducto = insertar("""
                insert into tb_productos (codigo, nombre_producto, id_marca, id_categoria, cod_unidad_medida, precio_venta, comision_fija)
                values (:c, :n, :m, :k, 59, 12.50, 2.00) returning id_producto
                """, "c", "POS-" + sufijo, "n", "Shampoo POS " + sufijo, "m", marca, "k", categoria);
        idLote = insertar("insert into tb_lotes (id_producto, costo_unitario, cantidad_inicial) values (:p, 6.80, 5) returning id_lote", "p", idProducto);
        jdbc.sql("update tb_lotes set cantidad_disponible = 5 where id_lote = :l").param("l", idLote).update();

        karla = empleada("Karla", true, null);
        ligia = empleada("Ligia", false, null);
        baja = empleada("Baja", true, "2026-01-02");
        conNit = insertar("""
                insert into tb_clientes (nombre, apellido, telefono, nit, nrc, razon_social)
                values ('Empresa', :a, '2222-0000', '06141234567890', '123456', 'Empresa, S.A.') returning id_cliente
                """, "a", "POS " + sufijo);
        sinNit = insertar("insert into tb_clientes (nombre, apellido, telefono) values ('Carmen', :a, '7000-0000') returning id_cliente", "a", "POS " + sufijo);
        idCita = cita(sinNit, "2099-03-02T09:00:00-06:00", "AGENDADA");
        idCancelada = cita(sinNit, "2099-03-02T11:00:00-06:00", "CANCELADA");
    }

    int empleada(String nombre, boolean comision, String fechaBaja) {
        return jdbc.sql("""
                        insert into tb_empleados (nombre_empleado, apellido, puesto, fecha_ingreso, sueldo_base_mensual, recibe_comision, fecha_baja)
                        values (:n, 'POS', 'Estilista', date '2026-01-01', 400.00, :c, cast(:b as date)) returning id_empleado
                        """)
                .param("n", nombre + " " + sufijo).param("c", comision).param("b", fechaBaja)
                .query(Integer.class).single();
    }

    int cita(int idCliente, String inicio, String estado) {
        int id = insertar("insert into tb_citas (id_cliente) values (:c) returning id_cita", "c", idCliente);
        jdbc.sql("""
                insert into tb_cita_servicios (id_cita, id_servicio, inicio, fin)
                values (:c, :s, cast(:i as timestamptz), cast(:i as timestamptz) + interval '1 hour')
                """).param("c", id).param("s", corte).param("i", inicio).update();
        if (!"AGENDADA".equals(estado)) {
            jdbc.sql("update tb_citas set estado = :e where id_cita = :c").param("e", estado).param("c", id).update();
        }
        return id;
    }

    ResultActions cobrar(String json) throws Exception {
        ResultActions r = mvc.perform(post("/api/ventas").with(authentication(sesion)).contentType(MediaType.APPLICATION_JSON).content(json));
        em.clear();
        return r;
    }

    ResultActions cobrarSinDejarRastro(String json) throws Exception {
        em.flush();
        jdbc.sql("savepoint antes_del_error").update();
        ResultActions r = cobrar(json);
        jdbc.sql("rollback to savepoint antes_del_error").update();
        em.clear();
        return r;
    }

    static String venta(String tipo, Integer idCliente, Integer idCita, String descuento, String motivo, String lineas, String pagos) {
        return """
                { "tipoDte": "%s", "idCliente": %s, "idCita": %s, "descuento": %s, "motivoDescuento": %s,
                  "detalle": [ %s ], "pagos": [ %s ] }
                """.formatted(tipo, idCliente, idCita, descuento, motivo == null ? "null" : "\"" + motivo + "\"", lineas, pagos);
    }

    static String servicio(int id, String precio, Integer idEmpleado) {
        return "{ \"idServicio\": %d, \"cantidad\": 1, \"precioUnitario\": %s, \"idEmpleado\": %s }".formatted(id, precio, idEmpleado);
    }

    static String producto(int id, int cantidad, String precio, Integer idEmpleado) {
        return "{ \"idProducto\": %d, \"cantidad\": %d, \"precioUnitario\": %s, \"idEmpleado\": %s }".formatted(id, cantidad, precio, idEmpleado);
    }

    static String pago(short forma, String monto, String referencia, String recibido) {
        return "{ \"idFormaPago\": %d, \"monto\": %s, \"referencia\": %s, \"montoRecibido\": %s }"
                .formatted(forma, monto, referencia == null ? "null" : "\"" + referencia + "\"", recibido);
    }

    long contar(String sql, Object... pares) {
        JdbcClient.StatementSpec s = jdbc.sql(sql);
        for (int i = 0; i < pares.length; i += 2) s = s.param((String) pares[i], pares[i + 1]);
        return s.query(Long.class).single();
    }

    @Test
    void cobrarUnaFactura() throws Exception {
        String json = venta("01", null, null, "5.00", "Clienta frecuente",
                servicio(corte, "35.00", karla) + ", " + producto(idProducto, 2, "12.50", karla),
                pago(tarjeta, "50.00", "004512", null) + ", " + pago(efectivo, "5.00", null, "10.00"));
        int idVenta = JsonPath.read(cobrar(json)
                .andDo(print())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoDte").value("01"))
                .andExpect(jsonPath("$.subtotalSinIva").value(48.67))
                .andExpect(jsonPath("$.iva").value(6.33))
                .andExpect(jsonPath("$.descuento").value(5.00))
                .andExpect(jsonPath("$.total").value(55.00))
                .andExpect(jsonPath("$.cambio").value(5.00))
                .andExpect(jsonPath("$.dte").value(nullValue()))
                .andReturn().getResponse().getContentAsString(), "$.idVenta");

        Map<String, Object> v = jdbc.sql("select id_caja, total, descuento, motivo_descuento, estado from tb_ventas where id_venta = :v")
                .param("v", idVenta).query().singleRow();
        assertEquals(idCaja, v.get("id_caja"));
        assertEquals("55.00", v.get("total").toString());
        assertEquals("Clienta frecuente", v.get("motivo_descuento"));
        assertEquals("COBRADA", v.get("estado"));
        List<Map<String, Object>> lineas = jdbc.sql("""
                        select descripcion, cod_unidad_medida, descuento, subtotal_sin_iva, iva, costo_peps
                          from tb_detalle_ventas where id_venta = :v order by id_detalle_venta
                        """).param("v", idVenta).query().listOfRows();
        assertEquals("Corte POS " + sufijo, lineas.get(0).get("descripcion"));
        assertEquals(99, ((Number) lineas.get(0).get("cod_unidad_medida")).intValue());
        assertEquals("2.92", lineas.get(0).get("descuento").toString());
        assertEquals("28.39", lineas.get(0).get("subtotal_sin_iva").toString());
        assertEquals(null, lineas.get(0).get("costo_peps"));
        assertEquals("2.08", lineas.get(1).get("descuento").toString());
        assertEquals("13.60", lineas.get(1).get("costo_peps").toString());
        assertEquals(3, contar("select cantidad_disponible::bigint from tb_lotes where id_lote = :l", "l", idLote));
        assertEquals(1, contar("""
                select count(*) from tb_movimientos_inventario m join tb_detalle_ventas d on d.id_detalle_venta = m.id_detalle_venta
                 where d.id_venta = :v and m.tipo = 'SALIDA_VENTA' and m.cantidad = -2
                """, "v", idVenta));
        List<String> comisiones = jdbc.sql("""
                        select c.tipo || ' ' || c.monto from tb_comisiones c join tb_detalle_ventas d on d.id_detalle_venta = c.id_detalle_venta
                         where d.id_venta = :v and c.motivo = 'VENTA' order by c.id_comision
                        """).param("v", idVenta).query(String.class).list();
        assertEquals(List.of("SERVICIO 2.84", "PRODUCTO 4.00"), comisiones);
        assertEquals("5.00", jdbc.sql("select cambio from tb_pagos where id_venta = :v and monto_recibido is not null")
                .param("v", idVenta).query(String.class).single());
        assertEquals(1, contar("select count(*) from tb_bitacora where modulo = 'VENTAS' and accion = 'COBRAR' and entidad_id = :v",
                "v", String.valueOf(idVenta)));
        mvc.perform(get("/api/cajas/actual").with(authentication(sesion)))
                .andExpect(jsonPath("$.caja.totalVentas").value(55.00))
                .andExpect(jsonPath("$.caja.efectivoEsperado").value(55.00));
    }

    @Test
    void creditoFiscalConPrecioDesdeYSinComision() throws Exception {
        int idVenta = JsonPath.read(cobrar(venta("03", conNit, null, "0", null,
                        servicio(keratina, "75.00", ligia), pago(efectivo, "75.00", null, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoDte").value("03"))
                .andExpect(jsonPath("$.subtotalSinIva").value(66.37))
                .andExpect(jsonPath("$.iva").value(8.63))
                .andExpect(jsonPath("$.total").value(75.00))
                .andExpect(jsonPath("$.cambio").value(0.00))
                .andReturn().getResponse().getContentAsString(), "$.idVenta");
        assertEquals(0, contar("""
                select count(*) from tb_comisiones c join tb_detalle_ventas d on d.id_detalle_venta = c.id_detalle_venta where d.id_venta = :v
                """, "v", idVenta));
    }

    @Test
    void cobrarUnaCita() throws Exception {
        String json = venta("01", sinNit, idCita, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null));
        int idVenta = JsonPath.read(cobrar(json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.idVenta");
        assertEquals("ATENDIDA", jdbc.sql("select estado from tb_citas where id_cita = :c").param("c", idCita).query(String.class).single());
        assertEquals(idCita, contar("select id_cita::bigint from tb_ventas where id_venta = :v", "v", idVenta));
        cobrar(json)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CITA_COBRADA"));
        cobrar(venta("01", sinNit, idCancelada, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"))
                .andExpect(jsonPath("$.mensaje").value("La cita está cancelada: no se puede cobrar."));
    }

    @Test
    void lasReglasDelCobro() throws Exception {
        String corte35 = servicio(corte, "35.00", karla);
        String efectivo35 = pago(efectivo, "35.00", null, null);
        cobrar("{ }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.tipoDte").value("Elige factura (01) o crédito fiscal (03)."))
                .andExpect(jsonPath("$.campos.lineas").value("Agrega al menos una línea."))
                .andExpect(jsonPath("$.campos.pagos").value("Agrega al menos un pago."));
        cobrar(venta("01", null, null, "0", null, servicio(corte, "30.00", karla), efectivo35))
                .andExpect(jsonPath("$.campos.lineas").value("La línea 1: el precio de Corte POS " + sufijo + " es $35.00."));
        cobrar(venta("01", null, null, "0", null, servicio(keratina, "50.00", karla), efectivo35))
                .andExpect(jsonPath("$.campos.lineas").value("La línea 1: el precio de Keratina POS " + sufijo + " es desde $60.00: no puede ser menor."));
        cobrar(venta("01", null, null, "0", null, servicio(corte, "35.00", null) + ", " + servicio(corte, "35.00", baja), efectivo35))
                .andExpect(jsonPath("$.campos.empleado-0").value("Elige quién lo hizo o lo vendió."))
                .andExpect(jsonPath("$.campos.empleado-1").value("Baja " + sufijo + " ya no trabaja en el salón."));
        cobrar(venta("01", null, null, "5.00", null, corte35, pago(efectivo, "30.00", null, null)))
                .andExpect(jsonPath("$.campos.motivoDescuento").value("Escribe el motivo del descuento."));
        cobrar(venta("01", null, null, "100.00", "Mucho", corte35, efectivo35))
                .andExpect(jsonPath("$.campos.descuento").value("No puede pasar de $35.00."));
        cobrar(venta("01", null, null, "0", null, corte35, pago(efectivo, "30.00", null, null)))
                .andExpect(jsonPath("$.campos.pagos").value("Los pagos suman $30.00 y el total es $35.00."));
        cobrar(venta("01", null, null, "0", null, corte35, pago(tarjeta, "35.00", null, null)))
                .andExpect(jsonPath("$.campos.pago-0").value(startsWith("Escribe la referencia")));
        cobrar(venta("01", null, null, "0", null, corte35, pago(tarjeta, "35.00", "1", "40.00")))
                .andExpect(jsonPath("$.campos.pago-0").value("Solo el efectivo lleva monto recibido."));
        cobrar(venta("01", null, null, "0", null, corte35, pago(efectivo, "35.00", null, "20.00")))
                .andExpect(jsonPath("$.campos.pago-0").value("Lo recibido no alcanza para $35.00."));
        cobrar(venta("03", null, null, "0", null, corte35, efectivo35))
                .andExpect(jsonPath("$.campos.cliente").value("El crédito fiscal necesita una clienta con NIT y NRC."));
        cobrar(venta("03", sinNit, null, "0", null, corte35, efectivo35))
                .andExpect(jsonPath("$.campos.cliente").value("Carmen no tiene NIT y NRC: complételos en Clientes."));
        assertEquals(0, contar("select count(*) from tb_ventas where id_caja = :c", "c", idCaja));
    }

    @Test
    void sinExistenciaNoSeGuardaNada() throws Exception {
        cobrarSinDejarRastro(venta("01", null, null, "0", null, producto(idProducto, 6, "12.50", karla), pago(efectivo, "75.00", null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"))
                .andExpect(jsonPath("$.mensaje").value("De Shampoo POS " + sufijo + " solo quedan 5 unidades."));
        assertEquals(0, contar("select count(*) from tb_ventas where id_caja = :c", "c", idCaja));
        assertEquals(5, contar("select cantidad_disponible::bigint from tb_lotes where id_lote = :l", "l", idLote));
    }

    @Test
    void sinCajaAbiertaNoSeCobra() throws Exception {
        jdbc.sql("update tb_cajas set estado = 'CERRADA', cerrada_en = now() where id_caja = :c").param("c", idCaja).update();
        cobrar(venta("01", null, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAJA_CERRADA"));
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void elContadorNoCobra() throws Exception {
        mvc.perform(post("/api/ventas").contentType(MediaType.APPLICATION_JSON).content("{ }")).andExpect(status().isForbidden());
    }
}

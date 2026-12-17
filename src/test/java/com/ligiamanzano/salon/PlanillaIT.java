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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlanillaIT {

    static final String QUINCENA = "/api/planillas/quincena";
    static final String INICIO = "2026-09-01";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired EntityManager em;

    Authentication sesionContador;
    Authentication sesionRecepcion;
    int ana;
    int beto;
    List<Integer> comisiones;
    int unidades;

    @BeforeEach
    void preparar() {
        String sufijo = String.valueOf(System.nanoTime() % 100000);
        sesionContador = sesion("prueba.plc" + sufijo, Rol.CONTADOR);
        sesionRecepcion = sesion("prueba.plr" + sufijo, Rol.RECEPCIONISTA);
        jdbc.sql("select pg_advisory_xact_lock(hashtext('prueba.planilla'))").query((rs, n) -> 0).list();
        assumeTrue(jdbc.sql("select count(*) from tb_planillas").query(Integer.class).single() == 0, "Ya hay planillas en esta base");
        ana = empleado("Ana", "600.00", null);
        beto = empleado("Beto", "500.00", "2026-09-10");
        List<Integer[]> libres = jdbc.sql("""
                        select d.id_detalle_venta, d.cantidad from tb_detalle_ventas d
                         where not exists (select 1 from tb_comisiones c where c.id_detalle_venta = d.id_detalle_venta)
                         order by d.id_detalle_venta limit 2
                        """)
                .query((rs, n) -> new Integer[]{rs.getInt(1), rs.getInt(2)}).list();
        assumeTrue(libres.size() == 2, "Faltan renglones de venta sin comisión");
        unidades = libres.get(1)[1];
        comisiones = List.of(
                comision(libres.get(0)[0], "SERVICIO", "300.00", "10", "30.00", "2026-09-03 10:00:00-06"),
                comision(libres.get(1)[0], "PRODUCTO", "50.00", null, "10.00", "2026-09-05 15:00:00-06"));
    }

    Authentication sesion(String nombre, Rol rol) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNombreUsuario(nombre);
        u.setNombreCompleto("Prueba Planilla");
        u.setContrasenaHash("sin-clave");
        u.setIdRol(rol.getId());
        u.setActivo(true);
        u = usuarios.save(u);
        return UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(u.getIdUsuario(), u.getNombreUsuario(), u.getNombreCompleto(), rol, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_" + rol.name())));
    }

    int empleado(String nombre, String sueldo, String baja) {
        return jdbc.sql("""
                        insert into tb_empleados (nombre_empleado, apellido, puesto, fecha_ingreso, fecha_baja, sueldo_base_mensual,
                                                  nup_afp, afp_administradora, numero_isss, activo)
                        values (:nombre, 'Prueba Planilla', 'Estilista', date '2020-01-06', cast(:baja as date), :sueldo,
                                '123456789012', 'CRECER', '123456789', :activo)
                        returning id_empleado
                        """)
                .param("nombre", nombre).param("baja", baja).param("sueldo", new BigDecimal(sueldo)).param("activo", baja == null)
                .query(Integer.class).single();
    }

    int comision(int detalle, String tipo, String base, String porcentaje, String monto, String fecha) {
        return jdbc.sql("""
                        insert into tb_comisiones (id_empleado, id_detalle_venta, tipo, base_sin_iva, porcentaje, monto, fecha)
                        values (:empleado, :detalle, :tipo, :base, :porcentaje, :monto, cast(:fecha as timestamptz))
                        returning id_comision
                        """)
                .param("empleado", ana).param("detalle", detalle).param("tipo", tipo).param("base", new BigDecimal(base))
                .param("porcentaje", porcentaje == null ? null : new BigDecimal(porcentaje)).param("monto", new BigDecimal(monto))
                .param("fecha", fecha)
                .query(Integer.class).single();
    }

    ResultActions enviar(MockHttpServletRequestBuilder peticion, String cuerpo) throws Exception {
        if (cuerpo != null) peticion = peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        ResultActions r = mvc.perform(peticion.with(authentication(sesionContador)));
        em.flush();
        em.clear();
        return r;
    }

    ResultActions sinDejarRastro(MockHttpServletRequestBuilder peticion, String cuerpo) throws Exception {
        em.flush();
        jdbc.sql("savepoint antes_del_error").update();
        ResultActions r = enviar(peticion, cuerpo);
        jdbc.sql("rollback to savepoint antes_del_error").update();
        em.clear();
        return r;
    }

    String de(int idEmpleado, String campo) {
        return "$.empleados[?(@.idEmpleado == " + idEmpleado + ")]." + campo;
    }

    @Test
    void quincenaCompleta() throws Exception {
        mvc.perform(get(QUINCENA).param("inicio", INICIO).with(authentication(sesionRecepcion))).andExpect(status().isForbidden());
        enviar(get(QUINCENA).param("inicio", "2026-09-03"), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.inicio").exists());
        enviar(get(QUINCENA).param("inicio", "2099-01-01"), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.inicio").value("Todavía no empieza."));

        enviar(get(QUINCENA).param("inicio", INICIO), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ABIERTA"))
                .andExpect(jsonPath("$.idPlanilla").value(nullValue()))
                .andExpect(jsonPath("$.porCerrar").value(nullValue()))
                .andExpect(jsonPath("$.fin").value("2026-09-15"))
                .andExpect(jsonPath("$.empleados.length()").value(2))
                .andExpect(jsonPath(de(ana, "serviciosSinIva")).value(contains(300.0)))
                .andExpect(jsonPath(de(ana, "comisionServicios")).value(contains(30.0)))
                .andExpect(jsonPath(de(ana, "productosVendidos")).value(contains(unidades)))
                .andExpect(jsonPath(de(ana, "comisionProductos")).value(contains(10.0)))
                .andExpect(jsonPath(de(ana, "devengado")).value(contains(340.0)))
                .andExpect(jsonPath(de(ana, "renta")).value(contains(11.85)))
                .andExpect(jsonPath(de(ana, "liquido")).value(contains(293.3)))
                .andExpect(jsonPath(de(beto, "diasSistema")).value(contains(10)))
                .andExpect(jsonPath(de(beto, "salario")).value(contains(166.67)))
                .andExpect(jsonPath(de(beto, "liquido")).value(contains(149.59)));

        sinDejarRastro(put(QUINCENA + "/" + INICIO + "/empleados/" + ana), "{\"otrosDescuentos\": 5, \"conVacacion\": false}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.motivo").exists());
        sinDejarRastro(put(QUINCENA + "/" + INICIO + "/empleados/" + ana), "{\"diasTrabajados\": 16, \"motivo\": \"x\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.diasTrabajados").exists());

        String abierta = enviar(put(QUINCENA + "/" + INICIO + "/empleados/" + ana), "{\"conVacacion\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idPlanilla").isNumber())
                .andExpect(jsonPath(de(ana, "vacacion")).value(contains(90.0)))
                .andExpect(jsonPath(de(ana, "liquido")).value(contains(366.0)))
                .andExpect(jsonPath(de(ana, "ajuste.conVacacion")).value(contains(true)))
                .andExpect(jsonPath("$.totales.liquido").value(515.59))
                .andReturn().getResponse().getContentAsString();
        int idPlanilla = JsonPath.read(abierta, "$.idPlanilla");

        sinDejarRastro(post(QUINCENA + "/" + INICIO + "/cerrar"), "{\"totalLiquido\": 515.60}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PLANILLA_CAMBIO"));

        enviar(post(QUINCENA + "/" + INICIO + "/cerrar"), "{\"totalLiquido\": 515.59}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADA"))
                .andExpect(jsonPath("$.cerradaPor").value("Prueba Planilla"))
                .andExpect(jsonPath("$.cerradaEn").isNotEmpty())
                .andExpect(jsonPath("$.reabrible").value(true))
                .andExpect(jsonPath("$.porCerrar").value("2026-09-16"))
                .andExpect(jsonPath(de(ana, "liquido")).value(contains(366.0)))
                .andExpect(jsonPath(de(ana, "productosVendidos")).value(contains(unidades)))
                .andExpect(jsonPath(de(ana, "ajuste.conVacacion")).value(contains(true)))
                .andExpect(jsonPath("$.totales.liquido").value(515.59));
        assertEquals(2, jdbc.sql("select count(*) from tb_comisiones where id_planilla = :id").param("id", idPlanilla).query(Integer.class).single());
        assertEquals(0, new BigDecimal("90.00").compareTo(jdbc.sql("select vacacion from tb_detalle_planillas where id_planilla = :id and id_empleado = :e")
                .param("id", idPlanilla).param("e", ana).query(BigDecimal.class).single()));

        enviar(get(QUINCENA + "/" + INICIO + "/empleados/" + ana + "/comisiones"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].idComision").value(comisiones.get(1)))
                .andExpect(jsonPath("$[0].tipo").value("PRODUCTO"))
                .andExpect(jsonPath("$[0].cantidad").value(unidades))
                .andExpect(jsonPath("$[0].fecha").value("2026-09-05T15:00:00-06:00"))
                .andExpect(jsonPath("$[1].porcentaje").value(10.0));

        sinDejarRastro(put(QUINCENA + "/" + INICIO + "/empleados/" + ana), "{\"conVacacion\": false}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PLANILLA_CERRADA"));
        sinDejarRastro(post(QUINCENA + "/2026-10-01/cerrar"), "{\"totalLiquido\": 0}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PLANILLA_EN_ORDEN"));
        enviar(get(QUINCENA), null).andExpect(status().isOk()).andExpect(jsonPath("$.inicio").value("2026-09-16"));
        enviar(get(QUINCENA).param("inicio", "2026-09-16"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.empleados[?(@.idEmpleado == " + beto + ")]").isEmpty());

        sinDejarRastro(post(QUINCENA + "/" + INICIO + "/reabrir"), "{\"motivo\": \" \"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.motivo").exists());
        enviar(post(QUINCENA + "/" + INICIO + "/reabrir"), "{\"motivo\": \"Faltó un descuento\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ABIERTA"))
                .andExpect(jsonPath("$.cerradaPor").value(nullValue()))
                .andExpect(jsonPath("$.porCerrar").value(nullValue()))
                .andExpect(jsonPath(de(ana, "vacacion")).value(contains(90.0)));
        assertEquals(0, jdbc.sql("select count(*) from tb_comisiones where id_planilla = :id").param("id", idPlanilla).query(Integer.class).single());
        assertEquals(0, jdbc.sql("select count(*) from tb_detalle_planillas where id_planilla = :id").param("id", idPlanilla).query(Integer.class).single());

        enviar(put(QUINCENA + "/" + INICIO + "/empleados/" + ana), "{\"conVacacion\": false, \"otrosDescuentos\": 0}")
                .andExpect(status().isOk()).andExpect(jsonPath(de(ana, "ajuste")).value(contains(nullValue())));

        List<String> acciones = jdbc.sql("select accion from tb_bitacora where modulo = 'PLANILLA' and entidad_id = :id order by id_bitacora")
                .param("id", String.valueOf(idPlanilla)).query(String.class).list();
        assertEquals(List.of("AJUSTAR", "CERRAR_QUINCENA", "REABRIR_QUINCENA", "AJUSTAR"), acciones);
    }

    @Test
    void aguinaldo() throws Exception {
        mvc.perform(get("/api/prestaciones").param("tipo", "AGUINALDO").param("anio", "2026").with(authentication(sesionRecepcion)))
                .andExpect(status().isForbidden());
        sinDejarRastro(get("/api/prestaciones").param("tipo", "VACACIONES").param("anio", "2026"), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.tipo").exists());
        String vista = enviar(get("/api/prestaciones").param("tipo", "AGUINALDO").param("anio", "2026"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.corte").value("2026-12-12"))
                .andExpect(jsonPath("$.pagoHasta").value("2026-12-20"))
                .andExpect(jsonPath(de(ana, "factor")).value(contains(19)))
                .andExpect(jsonPath(de(ana, "diasComputados")).value(contains(365)))
                .andExpect(jsonPath(de(ana, "monto")).value(contains(380.0)))
                .andExpect(jsonPath(de(ana, "estado")).value(contains("CALCULADA")))
                .andExpect(jsonPath("$.empleados[?(@.idEmpleado == " + beto + ")]").isEmpty())
                .andReturn().getResponse().getContentAsString();
        BigDecimal pendiente = new BigDecimal(JsonPath.read(vista, "$.totalPendiente").toString());

        sinDejarRastro(post("/api/prestaciones"), "{\"tipo\":\"AGUINALDO\",\"anio\":2026,\"fechaPago\":\"2026-12-11\",\"total\":" + pendiente + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.fechaPago").exists());
        sinDejarRastro(post("/api/prestaciones"), "{\"tipo\":\"AGUINALDO\",\"anio\":2026,\"fechaPago\":\"2026-12-12\",\"total\":1}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PRESTACION_CAMBIO"));
        enviar(post("/api/prestaciones"), "{\"tipo\":\"AGUINALDO\",\"anio\":2026,\"fechaPago\":\"2026-12-12\",\"total\":" + pendiente + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath(de(ana, "estado")).value(contains("PAGADA")))
                .andExpect(jsonPath(de(ana, "factor")).value(contains(19)))
                .andExpect(jsonPath(de(ana, "fechaPago")).value(contains("2026-12-12")))
                .andExpect(jsonPath("$.totalPendiente").value(0.0));
        assertEquals(1, jdbc.sql("select count(*) from tb_prestaciones where id_empleado = :e and exento_renta and exento_isss_afp and estado = 'PAGADA'")
                .param("e", ana).query(Integer.class).single());
        sinDejarRastro(post("/api/prestaciones"), "{\"tipo\":\"AGUINALDO\",\"anio\":2026,\"fechaPago\":\"2026-12-12\",\"total\":0}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PRESTACION_PAGADA"));

        enviar(get("/api/prestaciones").param("tipo", "QUINCENA_25").param("anio", "2027"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagoDesde").value("2027-01-15"))
                .andExpect(jsonPath(de(ana, "factor")).value(contains(0.5)))
                .andExpect(jsonPath(de(ana, "monto")).value(contains(300.0)));
    }
}

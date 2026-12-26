package com.ligiamanzano.salon;

import com.jayway.jsonpath.JsonPath;
import com.ligiamanzano.salon.caja.job.CierreCajaJob;
import com.ligiamanzano.salon.caja.service.CajaService;
import com.ligiamanzano.salon.security.Rol;
import com.ligiamanzano.salon.security.UsuarioAutenticado;
import com.ligiamanzano.salon.usuarios.entity.UsuarioEntity;
import com.ligiamanzano.salon.usuarios.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CajaIT {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired EntityManager em;
    @Autowired CajaService cajas;
    @Autowired ObjectProvider<CierreCajaJob> job;

    int idUsuario;
    Authentication sesion;
    short efectivo;
    short tarjeta;

    @BeforeEach
    void preparar() {
        jdbc.sql("update tb_cajas set estado = 'CERRADA', cerrada_en = now() where estado = 'ABIERTA'").update();
        String sufijo = String.valueOf(System.nanoTime() % 100000);
        UsuarioEntity u = new UsuarioEntity();
        u.setNombreUsuario("prueba.caja" + sufijo);
        u.setNombreCompleto("Prueba Caja " + sufijo);
        u.setContrasenaHash("sin-clave");
        u.setIdRol(Rol.RECEPCIONISTA.getId());
        u.setActivo(true);
        u = usuarios.save(u);
        idUsuario = u.getIdUsuario();
        sesion = UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(idUsuario, u.getNombreUsuario(), u.getNombreCompleto(), Rol.RECEPCIONISTA, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA")));
        efectivo = jdbc.sql("select id_forma_pago from tb_formas_pago where cod_forma_pago_mh = '01' limit 1").query(Short.class).single();
        tarjeta = jdbc.sql("select id_forma_pago from tb_formas_pago where cod_forma_pago_mh = '02' limit 1").query(Short.class).single();
    }

    ResultActions enviar(MockHttpServletRequestBuilder peticion, String json) throws Exception {
        ResultActions r = mvc.perform(peticion.with(authentication(sesion)).contentType(MediaType.APPLICATION_JSON).content(json));
        em.clear();
        return r;
    }

    ResultActions leer(String ruta) throws Exception {
        return mvc.perform(get(ruta).with(authentication(sesion)));
    }

    int venta(int idCaja, String total, String estado) {
        return jdbc.sql("""
                        insert into tb_ventas (id_caja, id_usuario, subtotal_sin_iva, iva, total, estado, anulada_en, id_usuario_anula, motivo_anulacion)
                        values (:caja, :u, cast(:t as numeric), 0, cast(:t as numeric), :estado,
                                case when :estado = 'ANULADA' then now() end,
                                case when :estado = 'ANULADA' then :u end,
                                case when :estado = 'ANULADA' then 'Prueba' end)
                        returning id_venta
                        """)
                .param("caja", idCaja).param("u", idUsuario).param("t", total).param("estado", estado)
                .query(Integer.class).single();
    }

    void pago(int idVenta, short forma, String monto, String referencia) {
        jdbc.sql("insert into tb_pagos (id_venta, id_forma_pago, monto, referencia) values (:v, :f, cast(:m as numeric), :r)")
                .param("v", idVenta).param("f", forma).param("m", monto).param("r", referencia).update();
    }

    long enBitacora(String accion, int idCaja) {
        return jdbc.sql("select count(*) from tb_bitacora where modulo = 'CAJA' and accion = :a and entidad = 'CAJA' and entidad_id = :id")
                .param("a", accion).param("id", String.valueOf(idCaja)).query(Long.class).single();
    }

    @Test
    void abrirLaCajaVenderYCerrarla() throws Exception {
        leer("/api/cajas/actual")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caja").value(nullValue()));
        enviar(post("/api/cajas"), "{ \"fondoInicial\": -1 }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.fondoInicial").value("No puede ser negativo"));
        enviar(post("/api/cajas"), "{ \"fondoInicial\": 99999999 }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.fondoInicial").value("El fondo inicial no puede pasar de $2,000.00"));

        int idCaja = JsonPath.read(enviar(post("/api/cajas"), "{ \"fondoInicial\": 50 }")
                .andDo(print())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fondoInicial").value(50.00))
                .andExpect(jsonPath("$.usuarioApertura").value(startsWith("Prueba Caja")))
                .andExpect(jsonPath("$.ventas").value(0))
                .andExpect(jsonPath("$.totalVentas").value(0.00))
                .andExpect(jsonPath("$.porFormaPago", hasSize(0)))
                .andExpect(jsonPath("$.efectivoEsperado").value(50.00))
                .andReturn().getResponse().getContentAsString(), "$.idCaja");
        enviar(post("/api/cajas"), "{ \"fondoInicial\": 10 }")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAJA_ABIERTA"))
                .andExpect(jsonPath("$.idCajaAbierta").value(idCaja));

        int v1 = venta(idCaja, "30.00", "COBRADA");
        pago(v1, efectivo, "30.00", null);
        int v2 = venta(idCaja, "20.00", "COBRADA");
        pago(v2, tarjeta, "20.00", "004512");
        int v3 = venta(idCaja, "10.00", "ANULADA");
        pago(v3, efectivo, "10.00", null);
        jdbc.sql("""
                insert into tb_reembolsos (id_venta, id_forma_pago, monto, id_caja, id_usuario, motivo)
                values (:v, :f, 10.00, :caja, :u, 'Prueba de devolución')
                """).param("v", v3).param("f", efectivo).param("caja", idCaja).param("u", idUsuario).update();

        leer("/api/cajas/actual")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caja.idCaja").value(idCaja))
                .andExpect(jsonPath("$.caja.ventas").value(2))
                .andExpect(jsonPath("$.caja.totalVentas").value(50.00))
                .andExpect(jsonPath("$.caja.porFormaPago[?(@.idFormaPago == " + efectivo + ")].monto").value(contains(30.00)))
                .andExpect(jsonPath("$.caja.porFormaPago[?(@.idFormaPago == " + tarjeta + ")].monto").value(contains(20.00)))
                .andExpect(jsonPath("$.caja.efectivoEsperado").value(80.00));

        enviar(post("/api/cajas/" + idCaja + "/cerrar"), "{ }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.efectivoContado").value("Escriba el efectivo contado"));
        enviar(post("/api/cajas/" + idCaja + "/cerrar"), "{ \"efectivoContado\": 78.50 }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCaja").value(idCaja))
                .andExpect(jsonPath("$.efectivoEsperado").value(80.00))
                .andExpect(jsonPath("$.efectivoContado").value(78.50))
                .andExpect(jsonPath("$.diferencia").value(-1.50))
                .andExpect(jsonPath("$.cerradaEn").value(endsWith("-06:00")));
        Map<String, Object> fila = jdbc.sql("select estado, efectivo_esperado, diferencia, id_usuario_cierre from tb_cajas where id_caja = :id")
                .param("id", idCaja).query().singleRow();
        assertEquals("CERRADA", fila.get("estado"));
        assertEquals("-1.50", fila.get("diferencia").toString());
        assertEquals(idUsuario, fila.get("id_usuario_cierre"));

        enviar(post("/api/cajas/" + idCaja + "/cerrar"), "{ \"efectivoContado\": 78.50 }")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAJA_CERRADA"));
        enviar(post("/api/cajas/0/cerrar"), "{ \"efectivoContado\": 1 }").andExpect(status().isNotFound());
        leer("/api/cajas/actual").andExpect(jsonPath("$.caja").value(nullValue()));
        assertEquals(1L, enBitacora("ABRIR", idCaja));
        assertEquals(1L, enBitacora("CERRAR", idCaja));
    }

    int abrirCaja() throws Exception {
        return JsonPath.read(enviar(post("/api/cajas"), "{ \"fondoInicial\": 50 }").andExpect(status().isCreated())
                .andExpect(jsonPath("$.cierreAutomatico").value(endsWith("-06:00")))
                .andExpect(jsonPath("$.cerradaEn").value(nullValue()))
                .andReturn().getResponse().getContentAsString(), "$.idCaja");
    }

    @Test
    void laCajaSeCierraSolaYElConteoQuedaPendiente() throws Exception {
        assertNull(job.getIfAvailable(), "en las pruebas no se cierra la caja de development");
        assertTrue(cajas.cerrarSiYaEsHora().isEmpty());

        int idCaja = abrirCaja();
        assertTrue(cajas.cerrarSiYaEsHora().orElseThrow().isAfter(Instant.now()));
        leer("/api/cajas/actual").andExpect(jsonPath("$.caja.idCaja").value(idCaja))
                .andExpect(jsonPath("$.porContar[?(@.idCaja == " + idCaja + ")]").isEmpty());
        pago(venta(idCaja, "30.00", "COBRADA"), efectivo, "30.00", null);
        em.flush();
        em.clear();
        jdbc.sql("update tb_cajas set abierta_en = now() - interval '2 days' where id_caja = :id").param("id", idCaja).update();

        assertTrue(cajas.cerrarSiYaEsHora().isEmpty());
        em.flush();
        em.clear();
        Map<String, Object> fila = jdbc.sql("select estado, efectivo_esperado, efectivo_contado, diferencia, id_usuario_cierre, cerrada_en from tb_cajas where id_caja = :id")
                .param("id", idCaja).query().singleRow();
        assertEquals("CERRADA", fila.get("estado"));
        assertEquals("80.00", fila.get("efectivo_esperado").toString());
        assertNull(fila.get("efectivo_contado"));
        assertNull(fila.get("diferencia"));
        assertNull(fila.get("id_usuario_cierre"));
        assertEquals(1L, jdbc.sql("select count(*) from tb_bitacora where modulo = 'CAJA' and accion = 'CERRAR' and entidad_id = :id and id_usuario is null")
                .param("id", String.valueOf(idCaja)).query(Long.class).single());

        String deEsa = "$.porContar[?(@.idCaja == " + idCaja + ")]";
        leer("/api/cajas/actual").andExpect(status().isOk())
                .andExpect(jsonPath("$.caja").value(nullValue()))
                .andExpect(jsonPath(deEsa + ".efectivoEsperado").value(contains(80.00)))
                .andExpect(jsonPath(deEsa + ".ventas").value(contains(1)))
                .andExpect(jsonPath(deEsa + ".cerradaEn").value(contains(endsWith("-06:00"))));

        //se puede abrir la de hoy sin haber contado la anterior
        int deHoy = abrirCaja();
        enviar(post("/api/cajas/" + idCaja + "/cerrar"), "{ \"efectivoContado\": 79.00 }").andExpect(status().isOk())
                .andExpect(jsonPath("$.efectivoEsperado").value(80.00))
                .andExpect(jsonPath("$.diferencia").value(-1.00));
        Map<String, Object> contada = jdbc.sql("select diferencia, id_usuario_cierre, cerrada_en from tb_cajas where id_caja = :id")
                .param("id", idCaja).query().singleRow();
        assertEquals("-1.00", contada.get("diferencia").toString());
        assertEquals(idUsuario, contada.get("id_usuario_cierre"));
        assertEquals(fila.get("cerrada_en"), contada.get("cerrada_en"));
        assertEquals(1L, enBitacora("CONTAR", idCaja));
        leer("/api/cajas/actual").andExpect(jsonPath("$.caja.idCaja").value(deHoy)).andExpect(jsonPath(deEsa).isEmpty());
        enviar(post("/api/cajas/" + idCaja + "/cerrar"), "{ \"efectivoContado\": 79.00 }").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAJA_CERRADA"));
    }

    @Test
    void lasFormasDePagoActivas() throws Exception {
        jdbc.sql("update tb_formas_pago set activo = false where id_forma_pago = :id").param("id", tarjeta).update();
        leer("/api/formas-pago")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.idFormaPago == " + efectivo + ")].codFormaPagoMh").value(contains("01")))
                .andExpect(jsonPath("$[?(@.idFormaPago == " + efectivo + ")].pideReferencia").value(contains(false)))
                .andExpect(jsonPath("$[?(@.idFormaPago == " + tarjeta + ")]").isEmpty());
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void elContadorNoCobra() throws Exception {
        mvc.perform(get("/api/cajas/actual")).andExpect(status().isForbidden());
        mvc.perform(get("/api/formas-pago")).andExpect(status().isForbidden());
        mvc.perform(post("/api/cajas").contentType(MediaType.APPLICATION_JSON).content("{ \"fondoInicial\": 1 }"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    void elAuditorNoCobra() throws Exception {
        mvc.perform(get("/api/cajas/actual")).andExpect(status().isForbidden());
    }
}

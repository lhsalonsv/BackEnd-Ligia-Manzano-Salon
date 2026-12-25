package com.ligiamanzano.salon;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "RECEPCIONISTA")
class PromocionesIT {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired EntityManager em;

    int especialidad;
    int servicio;
    int marca;
    int producto;

    int insertar(String sql, Object... pares) {
        JdbcClient.StatementSpec s = jdbc.sql(sql);
        for (int i = 0; i < pares.length; i += 2) s = s.param((String) pares[i], pares[i + 1]);
        return s.query(Integer.class).single();
    }

    @BeforeEach
    void preparar() {
        String sufijo = String.valueOf(System.nanoTime() % 100000);
        especialidad = insertar("insert into tb_especialidades (nombre_especialidad) values (:n) returning id_especialidad", "n", "Promo " + sufijo);
        servicio = insertar("insert into tb_servicios (nombre_servicio, id_especialidad, precio) values (:n, :e, 25.00) returning id_servicio",
                "n", "Servicio promo " + sufijo, "e", especialidad);
        marca = insertar("insert into tb_marcas (nombre_marca) values (:n) returning id_marca", "n", "Marca promo " + sufijo);
        int categoria = insertar("insert into tb_categorias (nombre_categoria) values (:n) returning id_categoria", "n", "Cat promo " + sufijo);
        producto = insertar("""
                insert into tb_productos (codigo, nombre_producto, id_marca, id_categoria, cod_unidad_medida, precio_venta, comision_fija)
                values (:c, :n, :m, :k, 59, 5.00, 0.50) returning id_producto
                """, "c", "PRO-" + sufijo, "n", "Ampolla promo " + sufijo, "m", marca, "k", categoria);
    }

    ResultActions pedir(HttpMethod metodo, String ruta, String json) throws Exception {
        ResultActions r = mvc.perform(request(metodo, "/api/promociones" + ruta).contentType(MediaType.APPLICATION_JSON).content(json == null ? "" : json));
        em.flush();
        em.clear();
        return r;
    }

    static String promo(String nombre, String tipo, String valor, Integer lleva, Integer paga, String alcance, Object ids) {
        return """
                { "nombre": "%s", "tipo": "%s", "valor": %s, "lleva": %s, "paga": %s, "alcance": "%s", "ids": %s }
                """.formatted(nombre, tipo, valor, lleva, paga, alcance, ids);
    }

    static String fechas(String desde, String hasta, String dias) {
        return "{ \"desde\": \"%s\", \"hasta\": %s, \"dias\": %s }".formatted(desde, hasta == null ? "null" : "\"" + hasta + "\"", dias);
    }

    int crear(String json) throws Exception {
        return JsonPath.read(pedir(HttpMethod.POST, "", json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.idPromocion");
    }

    List<String> acciones(int idPromocion) {
        return jdbc.sql("select accion from tb_bitacora where modulo = 'PROMOCIONES' and entidad_id = :i order by id_bitacora")
                .param("i", String.valueOf(idPromocion)).query(String.class).list();
    }

    @Test
    void crearEditarYDesactivar() throws Exception {
        String creada = pedir(HttpMethod.POST, "", promo("  Martes de tratamientos ", "PORCENTAJE", "20", null, null, "ESPECIALIDAD", List.of(especialidad)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Martes de tratamientos"))
                .andExpect(jsonPath("$.valor").value(20.0))
                .andExpect(jsonPath("$.lleva").value(nullValue()))
                .andExpect(jsonPath("$.ids", contains(especialidad)))
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.fechas", empty()))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(creada, "$.idPromocion");

        //cambia el alcance: los artículos anteriores salen antes por la llave foránea
        pedir(HttpMethod.PUT, "/" + id, promo("2x1 en ampollas", "LLEVA_PAGA", "null", 2, 1, "PRODUCTO", List.of(producto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("LLEVA_PAGA"))
                .andExpect(jsonPath("$.valor").value(nullValue()))
                .andExpect(jsonPath("$.lleva").value(2))
                .andExpect(jsonPath("$.paga").value(1))
                .andExpect(jsonPath("$.alcance").value("PRODUCTO"))
                .andExpect(jsonPath("$.ids", contains(producto)));
        pedir(HttpMethod.PATCH, "/" + id + "/activo", "{ \"activo\": false }").andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
        pedir(HttpMethod.PATCH, "/" + id + "/activo", "{ \"activo\": false }").andExpect(status().isOk());
        pedir(HttpMethod.PATCH, "/" + id + "/activo", "{ \"activo\": true }").andExpect(jsonPath("$.activo").value(true));
        pedir(HttpMethod.GET, "", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.idPromocion == " + id + ")].nombre", contains("2x1 en ampollas")));
        assertEquals(List.of("CREAR", "EDITAR", "DESACTIVAR", "ACTIVAR"), acciones(id));
    }

    @Test
    void programarCambiarYQuitarFechas() throws Exception {
        int id = crear(promo("Marca con descuento", "MONTO", "1.50", null, null, "MARCA", List.of(marca)));
        String conFechas = pedir(HttpMethod.POST, "/" + id + "/fechas", fechas("2026-12-01", null, "[4, 2]"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idPromocion").value(id))
                .andExpect(jsonPath("$.fechas[0].desde").value("2026-12-01"))
                .andExpect(jsonPath("$.fechas[0].hasta").value(nullValue()))
                .andExpect(jsonPath("$.fechas[0].dias", contains(2, 4)))
                .andReturn().getResponse().getContentAsString();
        int idFecha = JsonPath.read(conFechas, "$.fechas[0].idFecha");
        assertEquals("24", jdbc.sql("select dias from tb_promocion_fechas where id_fecha = :f").param("f", idFecha).query(String.class).single());

        pedir(HttpMethod.PUT, "/" + id + "/fechas/" + idFecha, fechas("2026-12-21", "2026-12-27", "[]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechas", hasSize(1)))
                .andExpect(jsonPath("$.fechas[0].hasta").value("2026-12-27"))
                .andExpect(jsonPath("$.fechas[0].dias", empty()));
        int otra = crear(promo("Otra", "MONTO", "1.00", null, null, "MARCA", List.of(marca)));
        pedir(HttpMethod.PUT, "/" + otra + "/fechas/" + idFecha, fechas("2026-12-21", null, "[]")).andExpect(status().isNotFound());
        pedir(HttpMethod.DELETE, "/" + id + "/fechas/" + idFecha, null).andExpect(status().isOk()).andExpect(jsonPath("$.fechas", empty()));
        pedir(HttpMethod.DELETE, "/" + id + "/fechas/" + idFecha, null).andExpect(status().isNotFound());
        assertEquals(List.of("CREAR", "PROGRAMAR", "PROGRAMAR", "QUITAR_FECHAS"), acciones(id));
    }

    @Test
    void lasReglasDeLaPromocion() throws Exception {
        List<Integer> ids = List.of(servicio);
        pedir(HttpMethod.POST, "", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombre").exists())
                .andExpect(jsonPath("$.campos.tipo").exists())
                .andExpect(jsonPath("$.campos.alcance").exists());
        pedir(HttpMethod.POST, "", promo("A".repeat(81), "PORCENTAJE", "100", null, null, "SERVICIO", "[]")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombre").exists())
                .andExpect(jsonPath("$.campos.valor").exists())
                .andExpect(jsonPath("$.campos.ids").exists());
        for (String valor : List.of("null", "0", "-1", "1.555", "10000")) {
            pedir(HttpMethod.POST, "", promo("Mal", "MONTO", valor, null, null, "SERVICIO", ids)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.campos.valor").exists());
        }
        pedir(HttpMethod.POST, "", promo("Mal", "LLEVA_PAGA", "null", 13, 0, "SERVICIO", ids)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.lleva").exists())
                .andExpect(jsonPath("$.campos.paga").exists());
        pedir(HttpMethod.POST, "", promo("Mal", "LLEVA_PAGA", "null", 2, 2, "SERVICIO", ids)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.paga").exists());
        pedir(HttpMethod.POST, "", promo("Mal", "MONTO", "1", null, null, "SERVICIO", List.of(servicio, servicio))).andExpect(jsonPath("$.campos.ids").exists());
        pedir(HttpMethod.POST, "", promo("Mal", "MONTO", "1", null, null, "SERVICIO", "[99999999]")).andExpect(jsonPath("$.campos.ids").exists());
        pedir(HttpMethod.PUT, "/99999999", promo("Nadie", "MONTO", "1", null, null, "SERVICIO", ids)).andExpect(status().isNotFound());
        pedir(HttpMethod.PATCH, "/99999999/activo", "{ \"activo\": true }").andExpect(status().isNotFound());
        pedir(HttpMethod.POST, "/99999999/fechas", fechas("2026-12-01", null, "[]")).andExpect(status().isNotFound());

        int id = crear(promo("Bien", "PRECIO_ESPECIAL", "9999.99", null, null, "SERVICIO", ids));
        pedir(HttpMethod.POST, "/" + id + "/fechas", "{}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.desde").exists());
        pedir(HttpMethod.POST, "/" + id + "/fechas", fechas("2026-12-10", "2026-12-09", "[]")).andExpect(jsonPath("$.campos.hasta").exists());
        pedir(HttpMethod.POST, "/" + id + "/fechas", fechas("2026-12-10", null, "[0, 8]")).andExpect(jsonPath("$.campos.dias").exists());
        //del jueves 10 al viernes 11 no hay martes
        pedir(HttpMethod.POST, "/" + id + "/fechas", fechas("2026-12-10", "2026-12-11", "[2]")).andExpect(jsonPath("$.campos.dias").exists());
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void elContadorNoEntra() throws Exception {
        pedir(HttpMethod.GET, "", null).andExpect(status().isForbidden());
        pedir(HttpMethod.POST, "", "{}").andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    void elAuditorNoEntra() throws Exception {
        pedir(HttpMethod.GET, "", null).andExpect(status().isForbidden());
        pedir(HttpMethod.PATCH, "/1/activo", "{ \"activo\": false }").andExpect(status().isForbidden());
    }

    @Test
    void elListadoDeProductosTraeLaMarca() throws Exception {
        String codigo = jdbc.sql("select codigo from tb_productos where id_producto = :p").param("p", producto).query(String.class).single();
        mvc.perform(request(HttpMethod.GET, "/api/productos").param("buscar", codigo)).andExpect(status().isOk())
                .andExpect(jsonPath("$..idMarca", contains(marca)));
    }
}

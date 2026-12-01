package com.ligiamanzano.salon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EspecialidadesYCategoriasIT {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    String sufijo;

    @BeforeEach
    void preparar() {
        sufijo = String.valueOf(System.nanoTime() % 100000);
    }

    ResultActions crear(String ruta, String campo, String nombre) throws Exception {
        return mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON)
                .content("{ \"" + campo + "\": " + (nombre == null ? "null" : "\"" + nombre + "\"") + " }"));
    }

    long bitacora(String modulo, String entidad, String nombre) {
        return jdbc.sql("""
                        select count(*) from tb_bitacora
                         where modulo = :modulo and accion = 'CREAR' and entidad = :entidad and descripcion like :texto
                        """)
                .param("modulo", modulo).param("entidad", entidad).param("texto", "%" + nombre)
                .query(Long.class).single();
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void agregarUnaEspecialidad() throws Exception {
        String nombre = "Maquillaje prueba " + sufijo;
        crear("/api/especialidades", "nombreEspecialidad", "  " + nombre + " ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idEspecialidad").isNumber())
                .andExpect(jsonPath("$.nombreEspecialidad").value(nombre))
                .andExpect(jsonPath("$.empleados", hasSize(0)));
        crear("/api/especialidades", "nombreEspecialidad", "MAQUÍLLAJE PRUEBA " + sufijo)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESPECIALIDAD_DUPLICADA"))
                .andExpect(jsonPath("$.mensaje").value("La especialidad " + nombre + " ya existe."))
                .andExpect(jsonPath("$.campos.nombreEspecialidad").value("Ya existe esta especialidad."));
        crear("/api/especialidades", "nombreEspecialidad", " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreEspecialidad").value("Escribe la especialidad"));
        crear("/api/especialidades", "nombreEspecialidad", "x".repeat(41))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreEspecialidad").value("Hasta 40 caracteres"));

        mvc.perform(get("/api/especialidades"))
                .andExpect(jsonPath("$[?(@.nombreEspecialidad == '" + nombre + "')].empleados", hasSize(1)));
        assertEquals(1L, bitacora("SERVICIOS", "ESPECIALIDAD", nombre));
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void agregarUnaCategoria() throws Exception {
        String nombre = "Accesorios prueba " + sufijo;
        crear("/api/categorias", "nombreCategoria", nombre)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idCategoria").isNumber())
                .andExpect(jsonPath("$.nombreCategoria").value(nombre));
        crear("/api/categorias", "nombreCategoria", "accesórios PRUEBA " + sufijo)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_DUPLICADA"))
                .andExpect(jsonPath("$.campos.nombreCategoria").value("Ya existe esta categoría."));
        crear("/api/categorias", "nombreCategoria", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreCategoria").value("Escribe la categoría"));
        crear("/api/categorias", "nombreCategoria", "x".repeat(41))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreCategoria").value("Hasta 40 caracteres"));

        mvc.perform(get("/api/categorias"))
                .andExpect(jsonPath("$[*].nombreCategoria", hasItem(nombre)));
        assertEquals(1L, bitacora("INVENTARIO", "CATEGORIA", nombre));
    }

    @Test
    @WithMockUser(roles = "RECEPCIONISTA")
    void recepcionNoAgrega() throws Exception {
        crear("/api/especialidades", "nombreEspecialidad", "No " + sufijo).andExpect(status().isForbidden());
        crear("/api/categorias", "nombreCategoria", "No " + sufijo).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void contadorNoAgrega() throws Exception {
        crear("/api/especialidades", "nombreEspecialidad", "No " + sufijo).andExpect(status().isForbidden());
        crear("/api/categorias", "nombreCategoria", "No " + sufijo).andExpect(status().isForbidden());
    }
}

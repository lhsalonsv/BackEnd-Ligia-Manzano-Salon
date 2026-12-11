package com.ligiamanzano.salon;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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

    ResultActions renombrar(String ruta, String campo, String nombre) throws Exception {
        return mvc.perform(put(ruta).contentType(MediaType.APPLICATION_JSON)
                .content("{ \"" + campo + "\": " + (nombre == null ? "null" : "\"" + nombre + "\"") + " }"));
    }

    int nuevo(String tabla, String columnaId, String columna, String nombre) {
        return jdbc.sql("insert into " + tabla + " (" + columna + ") values (:n) returning " + columnaId)
                .param("n", nombre).query(Integer.class).single();
    }

    int producto(String codigo, int idMarca, int idCategoria) {
        return jdbc.sql("""
                        insert into tb_productos (codigo, nombre_producto, id_marca, id_categoria, cod_unidad_medida, precio_venta, comision_fija)
                        values (:c, :c, :m, :k, 99, 10.00, 0.00) returning id_producto
                        """)
                .param("c", codigo).param("m", idMarca).param("k", idCategoria)
                .query(Integer.class).single();
    }

    String productoJson(String codigo, int idMarca, int idCategoria) {
        return """
                { "nombreProducto": "Producto prueba %s", "codigo": %s, "descripcion": null, "idMarca": %d, "idCategoria": %d,
                  "codUnidadMedida": 99, "precioVenta": 10.00, "comisionFija": 0.00, "stockMinimo": 0, "activo": true }
                """.formatted(sufijo, codigo, idMarca, idCategoria);
    }

    long bitacora(String modulo, String entidad, String nombre) {
        return bitacora(modulo, "CREAR", entidad, nombre);
    }

    long bitacora(String modulo, String accion, String entidad, String nombre) {
        return jdbc.sql("""
                        select count(*) from tb_bitacora
                         where modulo = :modulo and accion = :accion and entidad = :entidad and descripcion like :texto
                        """)
                .param("modulo", modulo).param("accion", accion).param("entidad", entidad).param("texto", "%" + nombre)
                .query(Long.class).single();
    }

    long cuantos(String tabla, String columnaId, int id) {
        return jdbc.sql("select count(*) from " + tabla + " where " + columnaId + " = :id").param("id", id).query(Long.class).single();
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
                .andExpect(jsonPath("$.campos.nombreEspecialidad").value("Escriba la especialidad"));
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
                .andExpect(jsonPath("$.campos.nombreCategoria").value("Escriba la categoría"));
        crear("/api/categorias", "nombreCategoria", "x".repeat(41))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreCategoria").value("Hasta 40 caracteres"));

        mvc.perform(get("/api/categorias"))
                .andExpect(jsonPath("$[*].nombreCategoria", hasItem(nombre)));
        assertEquals(1L, bitacora("INVENTARIO", "CATEGORIA", nombre));
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void corregirYBorrarUnaMarca() throws Exception {
        int idMarca = nuevo("tb_marcas", "id_marca", "nombre_marca", "Aurora prueba " + sufijo);
        int idOtra = nuevo("tb_marcas", "id_marca", "nombre_marca", "Élite prueba " + sufijo);
        int idCategoria = nuevo("tb_categorias", "id_categoria", "nombre_categoria", "Cat marca " + sufijo);

        renombrar("/api/marcas/" + idMarca, "nombreMarca", " Aurora Professional " + sufijo + " ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idMarca").value(idMarca))
                .andExpect(jsonPath("$.nombreMarca").value("Aurora Professional " + sufijo));
        renombrar("/api/marcas/" + idMarca, "nombreMarca", "aurora PROFESSIONAL " + sufijo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreMarca").value("aurora PROFESSIONAL " + sufijo));
        renombrar("/api/marcas/" + idMarca, "nombreMarca", "ELITE prueba " + sufijo)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("MARCA_DUPLICADA"))
                .andExpect(jsonPath("$.campos.nombreMarca").value("Ya existe esta marca."))
                .andExpect(jsonPath("$.idMarcaExistente").value(idOtra));
        renombrar("/api/marcas/" + idMarca, "nombreMarca", " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreMarca").value("Escriba la marca"));
        renombrar("/api/marcas/999999", "nombreMarca", "Nada " + sufijo).andExpect(status().isNotFound());
        assertEquals(1L, bitacora("INVENTARIO", "EDITAR", "MARCA", "a Aurora Professional " + sufijo));

        producto("MA1-" + sufijo, idMarca, idCategoria);
        mvc.perform(delete("/api/marcas/" + idMarca))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("MARCA_EN_USO"))
                .andExpect(jsonPath("$.mensaje").value("La usa 1 producto: cámbieles la marca antes de borrarla."));
        producto("MA2-" + sufijo, idMarca, idCategoria);
        mvc.perform(delete("/api/marcas/" + idMarca))
                .andExpect(jsonPath("$.mensaje").value("La usan 2 productos: cámbieles la marca antes de borrarla."));

        mvc.perform(delete("/api/marcas/" + idOtra)).andExpect(status().isNoContent());
        assertEquals(0L, cuantos("tb_marcas", "id_marca", idOtra));
        assertEquals(1L, bitacora("INVENTARIO", "BORRAR", "MARCA", "Élite prueba " + sufijo));
        mvc.perform(delete("/api/marcas/" + idOtra)).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void corregirYBorrarUnaCategoria() throws Exception {
        int idCategoria = nuevo("tb_categorias", "id_categoria", "nombre_categoria", "Capilar prueba " + sufijo);
        int idOtra = nuevo("tb_categorias", "id_categoria", "nombre_categoria", "Uñas prueba " + sufijo);
        int idMarca = nuevo("tb_marcas", "id_marca", "nombre_marca", "Marca cat " + sufijo);

        renombrar("/api/categorias/" + idCategoria, "nombreCategoria", "Cuidado capilar " + sufijo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCategoria").value(idCategoria))
                .andExpect(jsonPath("$.nombreCategoria").value("Cuidado capilar " + sufijo));
        renombrar("/api/categorias/" + idCategoria, "nombreCategoria", "UNAS PRUEBA " + sufijo)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_DUPLICADA"))
                .andExpect(jsonPath("$.campos.nombreCategoria").value("Ya existe esta categoría."));
        renombrar("/api/categorias/" + idCategoria, "nombreCategoria", "x".repeat(41))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreCategoria").value("Hasta 40 caracteres"));
        renombrar("/api/categorias/999999", "nombreCategoria", "Nada " + sufijo).andExpect(status().isNotFound());
        assertEquals(1L, bitacora("INVENTARIO", "EDITAR", "CATEGORIA", "a Cuidado capilar " + sufijo));

        int idProducto = producto("CA1-" + sufijo, idMarca, idCategoria);
        jdbc.sql("update tb_productos set activo = false where id_producto = :id").param("id", idProducto).update();
        mvc.perform(delete("/api/categorias/" + idCategoria))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_EN_USO"))
                .andExpect(jsonPath("$.mensaje").value("La usa 1 producto: cámbieles la categoría antes de borrarla."));

        mvc.perform(delete("/api/categorias/" + idOtra)).andExpect(status().isNoContent());
        assertEquals(0L, cuantos("tb_categorias", "id_categoria", idOtra));
        assertEquals(1L, bitacora("INVENTARIO", "BORRAR", "CATEGORIA", "Uñas prueba " + sufijo));
        mvc.perform(delete("/api/categorias/999999")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void corregirYBorrarUnaEspecialidad() throws Exception {
        int idEspecialidad = nuevo("tb_especialidades", "id_especialidad", "nombre_especialidad", "Uñas prueba " + sufijo);
        int idOtra = nuevo("tb_especialidades", "id_especialidad", "nombre_especialidad", "Pestañas prueba " + sufijo);
        int idEmpleada = jdbc.sql("""
                        insert into tb_empleados (nombre_empleado, apellido, puesto, fecha_ingreso, sueldo_base_mensual)
                        values ('Aaa Especial', :apellido, 'Estilista', date '2026-01-01', 400.00) returning id_empleado
                        """)
                .param("apellido", sufijo).query(Integer.class).single();
        jdbc.sql("insert into tb_empleado_especialidad (id_empleado, id_especialidad) values (:e, :s)")
                .param("e", idEmpleada).param("s", idEspecialidad).update();

        renombrar("/api/especialidades/" + idEspecialidad, "nombreEspecialidad", "Uñas y pedicura " + sufijo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idEspecialidad").value(idEspecialidad))
                .andExpect(jsonPath("$.nombreEspecialidad").value("Uñas y pedicura " + sufijo))
                .andExpect(jsonPath("$.empleados", hasSize(1)))
                .andExpect(jsonPath("$.empleados[0].idEmpleado").value(idEmpleada));
        renombrar("/api/especialidades/" + idEspecialidad, "nombreEspecialidad", "PESTANAS prueba " + sufijo)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESPECIALIDAD_DUPLICADA"))
                .andExpect(jsonPath("$.campos.nombreEspecialidad").value("Ya existe esta especialidad."));
        renombrar("/api/especialidades/" + idEspecialidad, "nombreEspecialidad", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreEspecialidad").value("Escriba la especialidad"));
        renombrar("/api/especialidades/999999", "nombreEspecialidad", "Nada " + sufijo).andExpect(status().isNotFound());
        assertEquals(1L, bitacora("SERVICIOS", "EDITAR", "ESPECIALIDAD", "a Uñas y pedicura " + sufijo));

        mvc.perform(delete("/api/especialidades/" + idEspecialidad))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESPECIALIDAD_EN_USO"))
                .andExpect(jsonPath("$.mensaje").value("La usa 1 empleada: cámbieles la especialidad antes de borrarla."));
        for (boolean activo : new boolean[] {true, false}) {
            jdbc.sql("insert into tb_servicios (nombre_servicio, id_especialidad, precio, activo) values (:n, :e, 20, :a)")
                    .param("n", "Servicio " + activo + " " + sufijo).param("e", idEspecialidad).param("a", activo).update();
        }
        mvc.perform(delete("/api/especialidades/" + idEspecialidad))
                .andExpect(jsonPath("$.mensaje").value(
                        "La usan 2 servicios (con los inactivos) y 1 empleada: cámbieles la especialidad antes de borrarla."));

        mvc.perform(delete("/api/especialidades/" + idOtra)).andExpect(status().isNoContent());
        assertEquals(0L, cuantos("tb_especialidades", "id_especialidad", idOtra));
        assertEquals(1L, bitacora("SERVICIOS", "BORRAR", "ESPECIALIDAD", "Pestañas prueba " + sufijo));
        mvc.perform(delete("/api/especialidades/" + idOtra)).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void losCodigosDeProductosYServicios() throws Exception {
        int idMarca = nuevo("tb_marcas", "id_marca", "nombre_marca", "Marca código " + sufijo);
        int idCategoria = nuevo("tb_categorias", "id_categoria", "nombre_categoria", "Cat código " + sufijo);
        producto(siguiente("V", 3), idMarca, idCategoria);
        String primero = siguiente("V", 1);
        String segundo = siguiente("V", 2);

        Integer idProducto = JsonPath.read(mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON)
                        .content(productoJson("null", idMarca, idCategoria)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value(primero))
                .andReturn().getResponse().getContentAsString(), "$.idProducto");
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON)
                        .content(productoJson("\"  \"", idMarca, idCategoria)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value(segundo));
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON)
                        .content(productoJson("\"mi-" + sufijo + "\"", idMarca, idCategoria)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("MI-" + sufijo));
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON)
                        .content(productoJson("\"" + primero.toLowerCase() + "\"", idMarca, idCategoria)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRODUCTO_DUPLICADO"));
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON)
                        .content(productoJson("\"con espacio\"", idMarca, idCategoria)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.codigo").value("Solo letras, números y guiones"));
        mvc.perform(put("/api/productos/" + idProducto).contentType(MediaType.APPLICATION_JSON)
                        .content(productoJson("null", idMarca, idCategoria)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(primero));

        int idCabello = id(especialidad(post("/api/especialidades"), "Cabello código " + sufijo, "\"z\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.letra").value("Z")), "$.idEspecialidad");
        int idColor = id(especialidad(post("/api/especialidades"), "Color código " + sufijo, "\" Z \"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.letra").value("Z")), "$.idEspecialidad");
        especialidad(post("/api/especialidades"), "Otra código " + sufijo, "\"v\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.letra").value("Una letra de la A a la Z, sin la V (es de los productos)"));
        especialidad(post("/api/especialidades"), "Otra código " + sufijo, "\"ZZ\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.letra").exists());
        int idVarias = id(especialidad(post("/api/especialidades"), "Varias código " + sufijo, "null")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.letra").value(nullValue())), "$.idEspecialidad");
        mvc.perform(get("/api/especialidades"))
                .andExpect(jsonPath("$[?(@.idEspecialidad == " + idColor + ")].letra").value(contains("Z")));

        String z1 = siguiente("Z", 1);
        String z2 = siguiente("Z", 2);
        int idCorte = id(servicio(post("/api/servicios"), "null", "Corte código", idCabello)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value(z1)), "$.idServicio");
        servicio(post("/api/servicios"), "null", "Tinte código", idColor)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value(z2));
        servicio(post("/api/servicios"), "\"zx-" + sufijo + "\"", "Manual código", idVarias)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("ZX-" + sufijo));
        servicio(post("/api/servicios"), "\"" + primero + "\"", "Choca producto", idCabello)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_DUPLICADO"))
                .andExpect(jsonPath("$.mensaje").value("Ese código ya es del producto «Producto prueba " + sufijo + "»."))
                .andExpect(jsonPath("$.campos.codigo").value("Ya hay un servicio o producto con este código."));
        servicio(post("/api/servicios"), "\"" + z1.toLowerCase() + "\"", "Choca servicio", idCabello)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Ese código ya es de «Corte código " + sufijo + "»."));
        servicio(post("/api/servicios"), "\"con espacio\"", "Mal código", idCabello)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.codigo").value("Hasta 25 letras, números o guiones"));
        mvc.perform(post("/api/productos").contentType(MediaType.APPLICATION_JSON)
                        .content(productoJson("\"" + z1 + "\"", idMarca, idCategoria)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PRODUCTO_DUPLICADO"))
                .andExpect(jsonPath("$.mensaje").value("Ese código ya es del servicio «Corte código " + sufijo + "»."))
                .andExpect(jsonPath("$.campos.codigo").value("Ya hay un servicio con este código."));

        int idSinCodigo = id(servicio(post("/api/servicios"), "null", "Sin código", idVarias)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value(nullValue())), "$.idServicio");
        especialidad(put("/api/especialidades/" + idVarias), "Varias código " + sufijo, "\"z\"")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.letra").value("Z"));
        String z3 = siguiente("Z", 1);
        servicio(put("/api/servicios/" + idSinCodigo), "null", "Sin código", idVarias)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(z3));
        servicio(put("/api/servicios/" + idCorte), "\"OTRO-" + sufijo + "\"", "Corte código", idCabello)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(z1));
        especialidad(put("/api/especialidades/" + idCabello), "Cabello código " + sufijo, "null")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.letra").value(nullValue()));
        mvc.perform(get("/api/servicios"))
                .andExpect(jsonPath("$.servicios[?(@.idServicio == " + idCorte + ")].codigo").value(contains(z1)));
        mvc.perform(get("/api/servicios/" + idCorte)).andExpect(jsonPath("$.codigo").value(z1));
    }

    String siguiente(String letra, int salto) {
        int mayor = jdbc.sql("""
                        select coalesce(max(substr(codigo, 2)::integer), 0)
                          from (select codigo from tb_servicios
                                union all select codigo from tb_productos
                                union all select regexp_split_to_table(valor, '\\s+') from tb_parametros
                                           where clave = 'CODIGOS_SISTEMA_ANTERIOR') c
                         where codigo ~ ('^' || :letra || '[0-9]{1,9}$')
                        """).param("letra", letra).query(Integer.class).single();
        return letra + String.format("%03d", mayor + salto);
    }

    ResultActions especialidad(MockHttpServletRequestBuilder peticion, String nombre, String letra) throws Exception {
        return mvc.perform(peticion.contentType(MediaType.APPLICATION_JSON)
                .content("{ \"nombreEspecialidad\": \"" + nombre + "\", \"letra\": " + letra + " }"));
    }

    ResultActions servicio(MockHttpServletRequestBuilder peticion, String codigo, String nombre, int idEspecialidad) throws Exception {
        return mvc.perform(peticion.contentType(MediaType.APPLICATION_JSON).content("""
                { "codigo": %s, "nombreServicio": "%s %s", "idEspecialidad": %d, "descripcion": null,
                  "duracionMin": 30, "precio": 10.00, "precioDesde": false }
                """.formatted(codigo, nombre, sufijo, idEspecialidad)));
    }

    static int id(ResultActions r, String ruta) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(), ruta);
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void losMensajesDelPrecio() throws Exception {
        String cuerpo = """
                { "codigo": null, "nombreServicio": "Precio %s", "idEspecialidad": 1, "descripcion": null,
                  "duracionMin": 30, "precio": %s, "precioDesde": false }
                """;
        mvc.perform(post("/api/servicios").contentType(MediaType.APPLICATION_JSON).content(cuerpo.formatted(sufijo, "-1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.precio").value("No puede ser negativo"));
        mvc.perform(post("/api/servicios").contentType(MediaType.APPLICATION_JSON).content(cuerpo.formatted(sufijo, "10.555")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.precio").value("Hasta 2 decimales"));
    }

    @Test
    @WithMockUser(roles = "RECEPCIONISTA")
    void recepcionAgregaYEdita() throws Exception {
        crear("/api/especialidades", "nombreEspecialidad", "Recepción " + sufijo).andExpect(status().isCreated());
        crear("/api/categorias", "nombreCategoria", "Recepción " + sufijo).andExpect(status().isCreated());
        crear("/api/marcas", "nombreMarca", "Recepción " + sufijo).andExpect(status().isCreated());
        for (String ruta : new String[] {"/api/marcas/0", "/api/categorias/0", "/api/especialidades/0"}) {
            mvc.perform(put(ruta).contentType(MediaType.APPLICATION_JSON).content("{ \"nombreMarca\": \"x\", \"nombreCategoria\": \"x\", \"nombreEspecialidad\": \"x\" }")).andExpect(status().isNotFound());
            mvc.perform(delete(ruta)).andExpect(status().isNotFound());
        }
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void contadorNoAgrega() throws Exception {
        crear("/api/especialidades", "nombreEspecialidad", "No " + sufijo).andExpect(status().isForbidden());
        crear("/api/categorias", "nombreCategoria", "No " + sufijo).andExpect(status().isForbidden());
    }
}

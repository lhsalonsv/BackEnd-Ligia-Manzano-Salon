package com.ligiamanzano.salon;

import com.jayway.jsonpath.JsonPath;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.security.Rol;
import com.ligiamanzano.salon.security.UsuarioAutenticado;
import com.ligiamanzano.salon.usuarios.entity.UsuarioEntity;
import com.ligiamanzano.salon.usuarios.repository.UsuarioRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AgendaIT {

    static final String LUNES = "2099-03-02";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired UsuarioRepository usuarios;

    String sufijo;
    int idEspecialidad;
    int idServicio;
    int idKarla;
    int idBaja;
    int idSinHorario;
    int idCita;
    int idCancelada;
    int idOtroDia;
    int idCliente;
    Authentication sesionRecepcion;

    int insertar(String sql, Map<String, ?> datos) {
        JdbcClient.StatementSpec s = jdbc.sql(sql);
        for (Map.Entry<String, ?> d : datos.entrySet()) s = s.param(d.getKey(), d.getValue());
        return s.query(Integer.class).single();
    }

    int empleada(String nombre, String baja) {
        return jdbc.sql("""
                        insert into tb_empleados (nombre_empleado, apellido, puesto, fecha_ingreso, sueldo_base_mensual, fecha_baja)
                        values (:nombre, 'Prueba', 'Estilista', date '2026-01-01', 400.00, cast(:baja as date)) returning id_empleado
                        """)
                .param("nombre", nombre)
                .param("baja", baja)
                .query(Integer.class)
                .single();
    }

    void bloque(int idEmpleado, int dia, String inicio, String fin) {
        jdbc.sql("insert into tb_horarios_empleado (id_empleado, dia_semana, hora_inicio, hora_fin) values (:e, :d, cast(:i as time), cast(:f as time))")
                .param("e", idEmpleado).param("d", dia).param("i", inicio).param("f", fin).update();
    }

    int cita(int idCliente, String notas) {
        return insertar("insert into tb_citas (id_cliente, notas) values (:c, :n) returning id_cita", Map.of("c", idCliente, "n", notas));
    }

    void servicio(int idCita, Integer idEmpleado, String inicio, String fin) {
        jdbc.sql("""
                insert into tb_cita_servicios (id_cita, id_servicio, id_empleado, inicio, fin)
                values (:c, :s, :e, cast(:i as timestamptz), cast(:f as timestamptz))
                """).param("c", idCita).param("s", idServicio).param("e", idEmpleado).param("i", inicio).param("f", fin).update();
    }

    @BeforeEach
    void preparar() {
        sufijo = String.valueOf(System.nanoTime() % 100000);
        jdbc.sql("update tb_horarios set abierto = true, hora_abre = time '08:00', hora_cierra = time '18:00' where dia_semana = 1").update();
        jdbc.sql("update tb_horarios set abierto = false, hora_abre = null, hora_cierra = null where dia_semana = 7").update();
        UsuarioEntity u = new UsuarioEntity();
        u.setNombreUsuario("prueba.age" + sufijo);
        u.setNombreCompleto("Prueba Agenda");
        u.setContrasenaHash("sin-clave");
        u.setIdRol(Rol.RECEPCIONISTA.getId());
        u.setActivo(true);
        u = usuarios.save(u);
        sesionRecepcion = UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(u.getIdUsuario(), u.getNombreUsuario(), u.getNombreCompleto(), Rol.RECEPCIONISTA, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA")));
        idEspecialidad = insertar("insert into tb_especialidades (nombre_especialidad) values (:n) returning id_especialidad",
                Map.of("n", "Agenda prueba " + sufijo));
        idServicio = insertar("""
                insert into tb_servicios (nombre_servicio, id_especialidad, duracion_min, precio)
                values (:n, :e, 90, 45.00) returning id_servicio
                """, Map.of("n", "Tinte prueba " + sufijo, "e", idEspecialidad));
        idKarla = empleada("Aaa Karla " + sufijo, null);
        idBaja = empleada("Aaa Baja " + sufijo, "2099-01-01");
        idSinHorario = empleada("Aaa Libre " + sufijo, null);
        jdbc.sql("insert into tb_empleado_especialidad (id_empleado, id_especialidad) values (:e, :s)")
                .param("e", idKarla).param("s", idEspecialidad).update();
        bloque(idKarla, 1, "13:00", "17:00");
        bloque(idKarla, 1, "08:00", "12:00");
        bloque(idBaja, 1, "08:00", "17:00");
        bloque(idSinHorario, 2, "08:00", "17:00");

        idCliente = insertar("""
                insert into tb_clientes (nombre, apellido, telefono, alergias)
                values ('Carmen', :a, '7000-0012', 'Sensible al amoníaco.') returning id_cliente
                """, Map.of("a", "Aguilar " + sufijo));
        idCita = cita(idCliente, "Trae foto del color");
        servicio(idCita, idKarla, LUNES + "T09:00:00-06:00", LUNES + "T10:30:00-06:00");
        servicio(idCita, null, LUNES + "T10:30:00-06:00", LUNES + "T11:15:00-06:00");
        idCancelada = cita(idCliente, "Se cancela");
        servicio(idCancelada, idKarla, LUNES + "T14:00:00-06:00", LUNES + "T15:00:00-06:00");
        jdbc.sql("update tb_citas set estado = 'CANCELADA' where id_cita = :c").param("c", idCancelada).update();
        idOtroDia = cita(idCliente, "Otro día");
        servicio(idOtroDia, idKarla, "2099-03-03T09:00:00-06:00", "2099-03-03T10:00:00-06:00");
    }

    @Test
    @WithMockUser(roles = "RECEPCIONISTA")
    void laAgendaDelDia() throws Exception {
        Map<String, Object> lunes = jdbc.sql("select abierto, hora_abre, hora_cierra from tb_horarios where dia_semana = 1").query().singleRow();
        boolean abierto = (Boolean) lunes.get("abierto");
        String karla = "$.estilistas[?(@.idEmpleado == " + idKarla + ")]";
        String cita = "$.citas[?(@.idCita == " + idCita + ")]";

        mvc.perform(get("/api/agenda").param("fecha", LUNES))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fecha").value(LUNES))
                .andExpect(jsonPath("$.horario.abierto").value(abierto))
                .andExpect(jsonPath("$.horario.horaAbre").value(abierto ? lunes.get("hora_abre").toString().substring(0, 5) : null))
                .andExpect(jsonPath(karla + ".nombre").value(contains("Aaa Karla " + sufijo + " Prueba")))
                .andExpect(jsonPath(karla + ".especialidades[*]").value(contains(idEspecialidad)))
                .andExpect(jsonPath(karla + ".bloques[*].horaInicio").value(contains("08:00", "13:00")))
                .andExpect(jsonPath(karla + ".bloques[*].horaFin").value(contains("12:00", "17:00")))
                .andExpect(jsonPath("$.estilistas[?(@.idEmpleado == " + idBaja + ")]").isEmpty())
                .andExpect(jsonPath("$.estilistas[?(@.idEmpleado == " + idSinHorario + ")]").isEmpty())
                .andExpect(jsonPath(cita + ".estado").value(contains("AGENDADA")))
                .andExpect(jsonPath(cita + ".notas").value(contains("Trae foto del color")))
                .andExpect(jsonPath(cita + ".idVenta").value(contains(nullValue())))
                .andExpect(jsonPath(cita + ".cliente.nombre").value(contains("Carmen")))
                .andExpect(jsonPath(cita + ".cliente.alergias").value(contains("Sensible al amoníaco.")))
                .andExpect(jsonPath(cita + ".inicio").value(contains(LUNES + "T09:00:00-06:00")))
                .andExpect(jsonPath(cita + ".fin").value(contains(LUNES + "T11:15:00-06:00")))
                .andExpect(jsonPath(cita + ".servicios[*].idEmpleado").value(contains(idKarla, null)))
                .andExpect(jsonPath(cita + ".servicios[*].empleado").value(contains("Aaa Karla " + sufijo + " Prueba", null)))
                .andExpect(jsonPath(cita + ".servicios[0].precio").value(contains(45.0)))
                .andExpect(jsonPath("$.citas[?(@.idCita == " + idCancelada + ")].estado").value(contains("CANCELADA")))
                .andExpect(jsonPath("$.citas[?(@.idCita == " + idOtroDia + ")]").isEmpty());
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    void unaCita() throws Exception {
        mvc.perform(get("/api/citas/" + idCita))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCita").value(idCita))
                .andExpect(jsonPath("$.inicio").value(LUNES + "T09:00:00-06:00"))
                .andExpect(jsonPath("$.servicios", hasSize(2)))
                .andExpect(jsonPath("$.servicios[0].nombreServicio").value("Tinte prueba " + sufijo))
                .andExpect(jsonPath("$.servicios[1].inicio").value(LUNES + "T10:30:00-06:00"));
        mvc.perform(get("/api/citas/0"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No se encontró la cita."));
        mvc.perform(get("/api/agenda")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void elContadorNoVeLaAgenda() throws Exception {
        mvc.perform(get("/api/agenda").param("fecha", LUNES)).andExpect(status().isForbidden());
        mvc.perform(get("/api/citas/" + idCita)).andExpect(status().isForbidden());
    }

    String cuerpo(String notas, String... servicios) {
        return "{ \"idCliente\": " + idCliente + ", \"notas\": " + (notas == null ? "null" : "\"" + notas + "\"")
                + ", \"servicios\": [ " + String.join(", ", servicios) + " ] }";
    }

    String tramo(Object idServicioCita, Integer idEmpleado, String inicio, String fin) {
        return "{ \"idServicio\": " + idServicioCita + ", \"idEmpleado\": " + idEmpleado
                + ", \"inicio\": \"" + inicio + "\", \"fin\": \"" + fin + "\" }";
    }

    String lunes(String hora) {
        return LUNES + "T" + hora + ":00-06:00";
    }

    ResultActions enviar(MockHttpServletRequestBuilder peticion, String json) throws Exception {
        return mvc.perform(peticion.with(authentication(sesionRecepcion)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void crearUnaCitaYSusChoques() throws Exception {
        String karla = "Aaa Karla " + sufijo;
        enviar(post("/api/citas"), cuerpo(null, tramo(idServicio, idKarla, lunes("10:00"), lunes("11:00"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("HORARIO_OCUPADO"))
                .andExpect(jsonPath("$.campos.empleado-0").value(karla + " ya tiene a Carmen Aguilar " + sufijo + " de 9:00 a 10:30."));
        enviar(post("/api/citas"), cuerpo(null,
                tramo(idServicio, idKarla, lunes("13:00"), lunes("13:45")), tramo(idServicio, idKarla, lunes("13:30"), lunes("14:00"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.empleado-1").value(karla + " ya tiene otro servicio de esta cita de 13:00 a 13:45."));

        int nueva = JsonPath.read(enviar(post("/api/citas"), cuerpo("Trae foto",
                        tramo(idServicio, idKarla, lunes("13:00"), lunes("14:30")), tramo(idServicio, null, lunes("14:30"), lunes("15:00"))))
                .andDo(print())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("AGENDADA"))
                .andExpect(jsonPath("$.notas").value("Trae foto"))
                .andExpect(jsonPath("$.inicio").value(lunes("13:00")))
                .andExpect(jsonPath("$.fin").value(lunes("15:00")))
                .andExpect(jsonPath("$.servicios[*].idEmpleado").value(contains(idKarla, null)))
                .andReturn().getResponse().getContentAsString(), "$.idCita");
        assertEquals(1L, jdbc.sql("""
                        select count(*) from tb_bitacora
                         where modulo = 'AGENDA' and accion = 'CREAR' and entidad = 'CITA' and entidad_id = :id
                        """).param("id", String.valueOf(nueva)).query(Long.class).single());

        enviar(post("/api/citas"), cuerpo(null, tramo(idServicio, idKarla, lunes("10:30"), lunes("11:30"))))
                .andExpect(status().isCreated());
    }

    @Test
    void lasReglasDeUnaCita() throws Exception {
        enviar(post("/api/citas"), "{ }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.cliente").value("Elija la clienta."))
                .andExpect(jsonPath("$.campos.servicios").value("Agregue al menos un servicio."));
        enviar(post("/api/citas"), cuerpo(null, tramo(0, null, lunes("09:00"), lunes("10:00"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.servicio-0").value("Ese servicio no existe."));
        enviar(post("/api/citas"), cuerpo(null, tramo(idServicio, null, "2099-03-08T09:00:00-06:00", "2099-03-08T10:00:00-06:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.inicio-0").value("El salón cierra ese día."));
        enviar(post("/api/citas"), cuerpo(null, tramo(idServicio, null, "2020-01-06T09:00:00-06:00", "2020-01-06T10:00:00-06:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.inicio-0").value("La cita no puede quedar en un día que ya pasó."));
        enviar(post("/api/citas"), cuerpo(null, tramo(idServicio, null, lunes("07:00"), lunes("08:00"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.inicio-0").value("Fuera del horario del salón (8:00 a 18:00)."));
        enviar(post("/api/citas"), cuerpo(null, tramo(idServicio, null, lunes("17:00"), "2099-03-03T09:00:00-06:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.inicio-0").value("El servicio tiene que empezar y terminar el mismo día."));
        enviar(post("/api/citas"), cuerpo(null,
                tramo(idServicio, null, lunes("09:00"), lunes("10:00")), tramo(idServicio, null, "2099-03-03T09:00:00-06:00", "2099-03-03T10:00:00-06:00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.inicio-1").value("Todos los servicios de la cita van el mismo día."));
        enviar(post("/api/citas"), cuerpo(null, tramo(idServicio, null, lunes("09:00"), lunes("09:03"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.duracion-0").value("La duración va de 5 a 600 minutos."));
        enviar(post("/api/citas"), cuerpo(null,
                tramo(idServicio, idSinHorario, lunes("09:00"), lunes("10:00")),
                tramo(idServicio, idKarla, lunes("12:00"), lunes("13:00")),
                tramo(idServicio, idBaja, lunes("15:00"), lunes("16:00"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.empleado-0").value("Aaa Libre " + sufijo + " no tiene la especialidad de Tinte prueba " + sufijo + "."))
                .andExpect(jsonPath("$.campos.empleado-1").value("Aaa Karla " + sufijo + " no trabaja de 12:00 a 13:00 ese día."))
                .andExpect(jsonPath("$.campos.empleado-2").value("Aaa Baja " + sufijo + " ya no trabaja en el salón."));
    }

    @Test
    void reprogramarUnaCita() throws Exception {
        enviar(put("/api/citas/" + idCita), cuerpo("Movida", tramo(idServicio, idKarla, lunes("09:30"), lunes("11:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notas").value("Movida"))
                .andExpect(jsonPath("$.inicio").value(lunes("09:30")))
                .andExpect(jsonPath("$.servicios", hasSize(1)));
        assertEquals(1L, jdbc.sql("select count(*) from tb_cita_servicios where id_cita = :id").param("id", idCita).query(Long.class).single());
        String despues = jdbc.sql("""
                        select datos_despues::text from tb_bitacora
                         where modulo = 'AGENDA' and accion = 'MOVER' and entidad = 'CITA' and entidad_id = :id
                        """).param("id", String.valueOf(idCita)).query(String.class).single();
        assertTrue(despues.contains("02/03/2099 9:30 a 11:00"), despues);

        enviar(put("/api/citas/" + idCancelada), cuerpo(null, tramo(idServicio, idKarla, lunes("14:00"), lunes("15:00"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"));
        enviar(put("/api/citas/0"), cuerpo(null, tramo(idServicio, idKarla, lunes("14:00"), lunes("15:00"))))
                .andExpect(status().isNotFound());
    }

    void moverA(int idCita, String desde, LocalDate dia) {
        jdbc.sql("""
                update tb_cita_servicios
                   set inicio = inicio + (cast(:dia as date) - cast(:desde as date)) * interval '1 day',
                       fin = fin + (cast(:dia as date) - cast(:desde as date)) * interval '1 day'
                 where id_cita = :c
                """).param("dia", dia.toString()).param("desde", desde).param("c", idCita).update();
    }

    ResultActions estado(int id, String estado) throws Exception {
        return enviar(patch("/api/citas/" + id + "/estado"), estado == null ? "{ }" : "{ \"estado\": \"" + estado + "\" }");
    }

    boolean activo(int id) {
        return jdbc.sql("select bool_and(activo) from tb_cita_servicios where id_cita = :id").param("id", id).query(Boolean.class).single();
    }

    long enBitacora(String accion, int id) {
        return jdbc.sql("""
                        select count(*) from tb_bitacora
                         where modulo = 'AGENDA' and accion = :accion and entidad = 'CITA' and entidad_id = :id
                        """).param("accion", accion).param("id", String.valueOf(id)).query(Long.class).single();
    }

    @Test
    void cambiarElEstadoDeUnaCita() throws Exception {
        estado(idCita, "EN_CURSO")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Solo se marca que llegó el mismo día de la cita (02/03/2099)."));
        moverA(idCita, LUNES, Fechas.hoy());
        estado(idCita, "EN_CURSO")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_CURSO"));
        estado(idCita, "NO_VINO")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"))
                .andExpect(jsonPath("$.mensaje").value("La cita está en curso: no se puede cambiar a no se presentó."));
        estado(idCita, "cancelada")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADA"));
        assertFalse(activo(idCita));
        assertEquals(1L, enBitacora("EDITAR", idCita));
        assertEquals(1L, enBitacora("CANCELAR", idCita));
        enviar(post("/api/citas"), cuerpo(null, tramo(idServicio, idKarla, lunes("09:00"), lunes("10:30"))))
                .andExpect(status().isCreated());

        estado(idOtroDia, "NO_VINO")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("La cita es el 03/03/2099: todavía no se puede marcar que no vino."));
        moverA(idOtroDia, "2099-03-03", Fechas.hoy().minusDays(1));
        estado(idOtroDia, "NO_VINO")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("NO_VINO"));
        assertTrue(activo(idOtroDia));

        estado(idCancelada, "EN_CURSO")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("La cita está cancelada: no se puede cambiar a en curso."));
        estado(idCancelada, "ATENDIDA")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.estado").value("Elija EN_CURSO, NO_VINO o CANCELADA."));
        estado(idCancelada, null).andExpect(status().isBadRequest());
        estado(0, "EN_CURSO").andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    void elAuditorNoAgenda() throws Exception {
        mvc.perform(post("/api/citas").contentType(MediaType.APPLICATION_JSON).content("{ }")).andExpect(status().isForbidden());
        mvc.perform(put("/api/citas/" + idCita).contentType(MediaType.APPLICATION_JSON).content("{ }")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/citas/" + idCita + "/estado").contentType(MediaType.APPLICATION_JSON).content("{ \"estado\": \"EN_CURSO\" }"))
                .andExpect(status().isForbidden());
    }
}

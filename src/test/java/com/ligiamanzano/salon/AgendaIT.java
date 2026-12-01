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

import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AgendaIT {

    static final String LUNES = "2099-03-02";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    String sufijo;
    int idEspecialidad;
    int idServicio;
    int idKarla;
    int idBaja;
    int idSinHorario;
    int idCita;
    int idCancelada;
    int idOtroDia;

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

        int idCliente = insertar("""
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
}

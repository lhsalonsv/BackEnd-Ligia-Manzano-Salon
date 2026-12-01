package com.ligiamanzano.salon.agenda.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class DisponibilidadRepository {

    public record Cliente(String nombre, boolean activo) {}

    public record Servicio(String nombre, int idEspecialidad, boolean activo) {}

    public record Empleada(String nombre, boolean trabaja) {}

    public record Choque(String cliente, Instant inicio, Instant fin) {}

    private final JdbcClient jdbc;

    public Optional<Cliente> cliente(int idCliente) {
        return jdbc.sql("select trim(nombre || ' ' || coalesce(apellido, '')) as nombre, activo from tb_clientes where id_cliente = :id")
                .param("id", idCliente)
                .query((rs, n) -> new Cliente(rs.getString("nombre"), rs.getBoolean("activo")))
                .optional();
    }

    public Optional<Servicio> servicio(int idServicio) {
        return jdbc.sql("select nombre_servicio, id_especialidad, activo from tb_servicios where id_servicio = :id")
                .param("id", idServicio)
                .query((rs, n) -> new Servicio(rs.getString("nombre_servicio"), rs.getInt("id_especialidad"), rs.getBoolean("activo")))
                .optional();
    }

    public Optional<Empleada> empleada(int idEmpleado, LocalDate fecha) {
        return jdbc.sql("""
                        select nombre_empleado, activo and (fecha_baja is null or fecha_baja > :fecha) as trabaja
                          from tb_empleados where id_empleado = :id
                        """)
                .param("id", idEmpleado)
                .param("fecha", fecha)
                .query((rs, n) -> new Empleada(rs.getString("nombre_empleado"), rs.getBoolean("trabaja")))
                .optional();
    }

    public boolean tieneEspecialidad(int idEmpleado, int idEspecialidad) {
        return jdbc.sql("select exists (select 1 from tb_empleado_especialidad where id_empleado = :e and id_especialidad = :s)")
                .param("e", idEmpleado)
                .param("s", idEspecialidad)
                .query(Boolean.class)
                .single();
    }

    public boolean trabajaEnEseTramo(int idEmpleado, short diaSemana, LocalTime desde, LocalTime hasta) {
        return jdbc.sql("""
                        select exists (select 1 from tb_horarios_empleado
                                        where id_empleado = :e and dia_semana = :d and hora_inicio <= :desde and hora_fin >= :hasta)
                        """)
                .param("e", idEmpleado)
                .param("d", diaSemana)
                .param("desde", desde)
                .param("hasta", hasta)
                .query(Boolean.class)
                .single();
    }

    public Optional<Choque> choque(int idEmpleado, OffsetDateTime inicio, OffsetDateTime fin, Integer idCitaPropia) {
        return jdbc.sql("""
                        select trim(cl.nombre || ' ' || coalesce(cl.apellido, '')) as cliente, cs.inicio, cs.fin
                          from tb_cita_servicios cs
                          join tb_citas c on c.id_cita = cs.id_cita
                          join tb_clientes cl on cl.id_cliente = c.id_cliente
                         where cs.id_empleado = :e and cs.activo
                           and cs.id_cita <> coalesce(cast(:propia as integer), -1)
                           and tstzrange(cs.inicio, cs.fin) && tstzrange(:inicio, :fin)
                         order by cs.inicio
                         limit 1
                        """)
                .param("e", idEmpleado)
                .param("propia", idCitaPropia)
                .param("inicio", inicio)
                .param("fin", fin)
                .query((rs, n) -> new Choque(rs.getString("cliente"),
                        rs.getObject("inicio", OffsetDateTime.class).toInstant(),
                        rs.getObject("fin", OffsetDateTime.class).toInstant()))
                .optional();
    }
}

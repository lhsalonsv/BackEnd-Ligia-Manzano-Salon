package com.ligiamanzano.salon.agenda.repository;

import com.ligiamanzano.salon.agenda.dto.BloqueDTO;
import com.ligiamanzano.salon.agenda.dto.CitaDTO;
import com.ligiamanzano.salon.agenda.dto.ClienteCitaDTO;
import com.ligiamanzano.salon.agenda.dto.EstilistaDTO;
import com.ligiamanzano.salon.agenda.dto.ServicioCitaDTO;
import com.ligiamanzano.salon.common.util.Fechas;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class CitaConsultaRepository {

    private static final String CITAS = """
            select c.id_cita, c.estado, c.notas, c.fecha_hora_inicio, c.fecha_hora_fin, v.id_venta,
                   cl.id_cliente, cl.nombre, cl.apellido, cl.telefono, cl.alergias
              from v_citas c
              join tb_clientes cl on cl.id_cliente = c.id_cliente
              left join tb_ventas v on v.id_cita = c.id_cita
            """;

    private final JdbcClient jdbc;

    public List<EstilistaDTO> estilistas(short diaSemana) {
        Map<Integer, EstilistaDTO> porEmpleada = new LinkedHashMap<>();
        jdbc.sql("""
                        select e.id_empleado, e.nombre_empleado || ' ' || e.apellido as nombre,
                               array(select ee.id_especialidad from tb_empleado_especialidad ee
                                      where ee.id_empleado = e.id_empleado order by ee.id_especialidad) as especialidades,
                               h.hora_inicio, h.hora_fin
                          from tb_empleados e
                          join tb_horarios_empleado h on h.id_empleado = e.id_empleado and h.dia_semana = :dia
                         where e.activo and e.fecha_baja is null
                         order by nombre, e.id_empleado, h.hora_inicio
                        """)
                .param("dia", diaSemana)
                .query(rs -> {
                    EstilistaDTO e = porEmpleada.computeIfAbsent(rs.getInt("id_empleado"), id -> {
                        try {
                            return new EstilistaDTO(id, rs.getString("nombre"), enteros(rs.getArray("especialidades")), new ArrayList<>());
                        } catch (SQLException ex) {
                            throw new IllegalStateException(ex);
                        }
                    });
                    e.bloques().add(new BloqueDTO(rs.getObject("hora_inicio", LocalTime.class), rs.getObject("hora_fin", LocalTime.class)));
                });
        return new ArrayList<>(porEmpleada.values());
    }

    public List<CitaDTO> delDia(LocalDate fecha) {
        return conServicios(jdbc.sql(CITAS + """
                         where (c.fecha_hora_inicio at time zone 'America/El_Salvador')::date = :fecha
                         order by c.fecha_hora_inicio, c.id_cita
                        """)
                .param("fecha", fecha)
                .query((rs, n) -> convertirADTO(rs))
                .list());
    }

    public Optional<CitaDTO> una(int idCita) {
        return conServicios(jdbc.sql(CITAS + " where c.id_cita = :id")
                .param("id", idCita)
                .query((rs, n) -> convertirADTO(rs))
                .list()).stream().findFirst();
    }

    public boolean tieneVenta(int idCita) {
        return jdbc.sql("select exists (select 1 from tb_ventas where id_cita = :id)")
                .param("id", idCita)
                .query(Boolean.class)
                .single();
    }

    private List<CitaDTO> conServicios(List<CitaDTO> citas) {
        if (citas.isEmpty()) return citas;
        Map<Integer, List<ServicioCitaDTO>> porCita = new HashMap<>();
        jdbc.sql("""
                        select cs.id_cita_servicio, cs.id_cita, cs.id_servicio, s.nombre_servicio, s.precio, cs.id_empleado,
                               e.nombre_empleado || ' ' || e.apellido as empleado, cs.inicio, cs.fin
                          from tb_cita_servicios cs
                          join tb_servicios s on s.id_servicio = cs.id_servicio
                          left join tb_empleados e on e.id_empleado = cs.id_empleado
                         where cs.id_cita in (:ids)
                         order by cs.inicio, cs.id_cita_servicio
                        """)
                .param("ids", citas.stream().map(CitaDTO::idCita).toList())
                .query(rs -> {
                    porCita.computeIfAbsent(rs.getInt("id_cita"), id -> new ArrayList<>()).add(new ServicioCitaDTO(
                            rs.getInt("id_cita_servicio"),
                            rs.getInt("id_servicio"),
                            rs.getString("nombre_servicio"),
                            rs.getBigDecimal("precio"),
                            rs.getObject("id_empleado", Integer.class),
                            rs.getString("empleado"),
                            hora(rs, "inicio"),
                            hora(rs, "fin")));
                });
        return citas.stream()
                .map(c -> new CitaDTO(c.idCita(), c.estado(), c.notas(), c.idVenta(), c.cliente(), c.inicio(), c.fin(),
                        porCita.getOrDefault(c.idCita(), List.of())))
                .toList();
    }

    private static CitaDTO convertirADTO(ResultSet rs) throws SQLException {
        return new CitaDTO(
                rs.getInt("id_cita"),
                rs.getString("estado"),
                rs.getString("notas"),
                rs.getObject("id_venta", Integer.class),
                new ClienteCitaDTO(rs.getInt("id_cliente"), rs.getString("nombre"), rs.getString("apellido"),
                        rs.getString("telefono"), rs.getString("alergias")),
                hora(rs, "fecha_hora_inicio"),
                hora(rs, "fecha_hora_fin"),
                List.of());
    }

    private static OffsetDateTime hora(ResultSet rs, String columna) throws SQLException {
        OffsetDateTime valor = rs.getObject(columna, OffsetDateTime.class);
        return valor == null ? null : Fechas.local(valor).truncatedTo(ChronoUnit.SECONDS);
    }

    private static List<Integer> enteros(Array arreglo) throws SQLException {
        if (arreglo == null) return List.of();
        List<Integer> lista = new ArrayList<>();
        for (Object o : (Object[]) arreglo.getArray()) lista.add(((Number) o).intValue());
        return lista;
    }
}

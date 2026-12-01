package com.ligiamanzano.salon.agenda.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "tb_cita_servicios")
@Getter
@Setter
public class CitaServicioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cita_servicio")
    private Integer idCitaServicio;

    @Column(name = "id_cita", nullable = false)
    private Integer idCita;

    @Column(name = "id_servicio", nullable = false)
    private Integer idServicio;

    @Column(name = "id_empleado")
    private Integer idEmpleado;

    @Column(name = "inicio", nullable = false)
    private Instant inicio;

    @Column(name = "fin", nullable = false)
    private Instant fin;

    @Column(name = "activo", nullable = false, insertable = false, updatable = false)
    private Boolean activo;
}

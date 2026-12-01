package com.ligiamanzano.salon.agenda.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "tb_citas")
@Getter
@Setter
public class CitaEntity {

    public static final String AGENDADA = "AGENDADA";
    public static final String EN_CURSO = "EN_CURSO";
    public static final String NO_VINO = "NO_VINO";
    public static final String CANCELADA = "CANCELADA";
    public static final String ATENDIDA = "ATENDIDA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cita")
    private Integer idCita;

    @Column(name = "id_cliente", nullable = false)
    private Integer idCliente;

    @Column(name = "estado", nullable = false, length = 15)
    private String estado;

    @Column(name = "notas", length = 300)
    private String notas;

    @Column(name = "id_usuario_crea")
    private Integer idUsuarioCrea;

    @Column(name = "creada_en", nullable = false, insertable = false, updatable = false)
    private Instant creadaEn;
}

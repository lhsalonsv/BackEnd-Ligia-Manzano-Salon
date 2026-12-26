package com.ligiamanzano.salon.caja.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "tb_cajas")
@Getter
@Setter
public class CajaEntity {

    public static final String ABIERTA = "ABIERTA";
    public static final String CERRADA = "CERRADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_caja")
    private Integer idCaja;

    @Column(name = "fecha", nullable = false, insertable = false, updatable = false)
    private LocalDate fecha;

    @Column(name = "id_usuario_apertura", nullable = false)
    private Integer idUsuarioApertura;

    @Column(name = "abierta_en", nullable = false, insertable = false, updatable = false)
    private Instant abiertaEn;

    @Column(name = "fondo_inicial", nullable = false, precision = 12, scale = 2)
    private BigDecimal fondoInicial;

    @Column(name = "id_usuario_cierre")
    private Integer idUsuarioCierre;

    @Column(name = "cerrada_en")
    private Instant cerradaEn;

    @Column(name = "efectivo_esperado", precision = 12, scale = 2)
    private BigDecimal efectivoEsperado;

    @Column(name = "efectivo_contado", precision = 12, scale = 2)
    private BigDecimal efectivoContado;

    @Column(name = "diferencia", precision = 12, scale = 2)
    private BigDecimal diferencia;

    @Column(name = "estado", nullable = false, length = 10)
    private String estado;

    //el cierre automático deja el efectivo sin contar
    public boolean porContar() {
        return CERRADA.equals(estado) && efectivoEsperado != null && efectivoContado == null && idUsuarioCierre == null;
    }
}

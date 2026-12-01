package com.ligiamanzano.salon.ventas.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "tb_ventas")
@Getter
@Setter
public class VentaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venta")
    private Integer idVenta;

    @Column(name = "id_caja", nullable = false)
    private Integer idCaja;

    @Column(name = "id_cliente")
    private Integer idCliente;

    @Column(name = "id_cita")
    private Integer idCita;

    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "fecha_hora", nullable = false, insertable = false, updatable = false)
    private Instant fechaHora;

    @Column(name = "subtotal_sin_iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotalSinIva;

    @Column(name = "iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal iva;

    @Column(name = "descuento", nullable = false, precision = 12, scale = 2)
    private BigDecimal descuento;

    @Column(name = "motivo_descuento", length = 100)
    private String motivoDescuento;

    @Column(name = "total", nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(name = "estado", nullable = false, length = 10)
    private String estado;
}

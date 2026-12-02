package com.ligiamanzano.salon.ventas.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "tb_reembolsos")
@Getter
@Setter
public class ReembolsoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reembolso")
    private Integer idReembolso;

    @Column(name = "id_venta", nullable = false)
    private Integer idVenta;

    @Column(name = "id_dte_nc")
    private Integer idDteNc;

    @Column(name = "id_invalidacion")
    private Integer idInvalidacion;

    @Column(name = "id_forma_pago", nullable = false)
    private Short idFormaPago;

    @Column(name = "monto", nullable = false, precision = 12, scale = 2)
    private BigDecimal monto;

    @Column(name = "referencia", length = 40)
    private String referencia;

    @Column(name = "id_caja", nullable = false)
    private Integer idCaja;

    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "motivo", nullable = false, length = 200)
    private String motivo;

    @Column(name = "creado_en", nullable = false, insertable = false, updatable = false)
    private Instant creadoEn;
}

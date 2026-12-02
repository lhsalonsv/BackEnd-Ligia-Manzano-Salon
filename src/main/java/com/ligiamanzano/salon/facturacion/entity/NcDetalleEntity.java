package com.ligiamanzano.salon.facturacion.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "tb_nc_detalle")
@Getter
@Setter
public class NcDetalleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_nc_detalle")
    private Integer idNcDetalle;

    @Column(name = "id_dte", nullable = false)
    private Integer idDte;

    @Column(name = "id_detalle_venta", nullable = false)
    private Integer idDetalleVenta;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "monto_sin_iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoSinIva;
}

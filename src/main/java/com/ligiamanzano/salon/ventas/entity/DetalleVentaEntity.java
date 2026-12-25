package com.ligiamanzano.salon.ventas.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "tb_detalle_ventas")
@Getter
@Setter
public class DetalleVentaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle_venta")
    private Integer idDetalleVenta;

    @Column(name = "id_venta", nullable = false)
    private Integer idVenta;

    @Column(name = "id_producto")
    private Integer idProducto;

    @Column(name = "id_servicio")
    private Integer idServicio;

    @Column(name = "id_empleado")
    private Integer idEmpleado;

    @Column(name = "descripcion", nullable = false, length = 1000)
    private String descripcion;

    @Column(name = "cod_unidad_medida", nullable = false)
    private Short codUnidadMedida;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    @Column(name = "precio_unitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    @Column(name = "descuento", nullable = false, precision = 12, scale = 2)
    private BigDecimal descuento;

    @Column(name = "id_promocion")
    private Integer idPromocion;

    @Column(name = "descuento_promocion", nullable = false, precision = 12, scale = 2)
    private BigDecimal descuentoPromocion;

    @Column(name = "descuento_pct", precision = 5, scale = 2)
    private BigDecimal descuentoPct;

    @Column(name = "motivo_descuento", length = 100)
    private String motivoDescuento;

    @Column(name = "subtotal_sin_iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotalSinIva;

    @Column(name = "iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal iva;

    @Column(name = "costo_peps", precision = 12, scale = 2)
    private BigDecimal costoPeps;
}

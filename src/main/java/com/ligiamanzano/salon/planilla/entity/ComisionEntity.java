package com.ligiamanzano.salon.planilla.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "tb_comisiones")
@Getter
@Setter
public class ComisionEntity {

    public static final String SERVICIO = "SERVICIO";
    public static final String PRODUCTO = "PRODUCTO";
    public static final String VENTA = "VENTA";
    public static final String NOTA_CREDITO = "NOTA_CREDITO";
    public static final String ANULACION = "ANULACION";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_comision")
    private Integer idComision;

    @Column(name = "id_empleado", nullable = false)
    private Integer idEmpleado;

    @Column(name = "id_detalle_venta", nullable = false)
    private Integer idDetalleVenta;

    @Column(name = "id_dte_origen")
    private Integer idDteOrigen;

    @Column(name = "id_planilla")
    private Integer idPlanilla;

    @Column(name = "tipo", nullable = false, length = 10)
    private String tipo;

    @Column(name = "motivo", nullable = false, length = 15)
    private String motivo;

    @Column(name = "base_sin_iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal baseSinIva;

    @Column(name = "porcentaje", precision = 5, scale = 2)
    private BigDecimal porcentaje;

    @Column(name = "monto", nullable = false, precision = 12, scale = 2)
    private BigDecimal monto;

    @Column(name = "fecha", nullable = false, insertable = false, updatable = false)
    private Instant fecha;
}

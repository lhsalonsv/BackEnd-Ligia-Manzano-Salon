package com.ligiamanzano.salon.promociones.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "tb_promociones")
@Getter
@Setter
public class PromocionEntity {

    public static final String PORCENTAJE = "PORCENTAJE";
    public static final String MONTO = "MONTO";
    public static final String PRECIO_ESPECIAL = "PRECIO_ESPECIAL";
    public static final String LLEVA_PAGA = "LLEVA_PAGA";

    public static final String PRODUCTO = "PRODUCTO";
    public static final String MARCA = "MARCA";
    public static final String SERVICIO = "SERVICIO";
    public static final String ESPECIALIDAD = "ESPECIALIDAD";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_promocion")
    private Integer idPromocion;

    @Column(name = "nombre", nullable = false, length = 80)
    private String nombre;

    @Column(name = "tipo", nullable = false, length = 15)
    private String tipo;

    @Column(name = "valor", precision = 6, scale = 2)
    private BigDecimal valor;

    @Column(name = "lleva")
    private Short lleva;

    @Column(name = "paga")
    private Short paga;

    @Column(name = "alcance", nullable = false, length = 12)
    private String alcance;

    @Column(name = "activo", nullable = false)
    private boolean activo;
}

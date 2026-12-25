package com.ligiamanzano.salon.promociones.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "tb_promocion_articulos")
@Getter
@NoArgsConstructor
public class PromocionArticuloEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_promocion_articulo")
    private Integer idPromocionArticulo;

    @Column(name = "id_promocion", nullable = false)
    private Integer idPromocion;

    @Column(name = "alcance", nullable = false, length = 12)
    private String alcance;

    @Column(name = "id_producto")
    private Integer idProducto;

    @Column(name = "id_marca")
    private Integer idMarca;

    @Column(name = "id_servicio")
    private Integer idServicio;

    @Column(name = "id_especialidad")
    private Integer idEspecialidad;

    public PromocionArticuloEntity(Integer idPromocion, String alcance, Integer idArticulo) {
        this.idPromocion = idPromocion;
        this.alcance = alcance;
        switch (alcance) {
            case PromocionEntity.PRODUCTO -> this.idProducto = idArticulo;
            case PromocionEntity.MARCA -> this.idMarca = idArticulo;
            case PromocionEntity.SERVICIO -> this.idServicio = idArticulo;
            default -> this.idEspecialidad = idArticulo;
        }
    }

    public Integer idArticulo() {
        return switch (alcance) {
            case PromocionEntity.PRODUCTO -> idProducto;
            case PromocionEntity.MARCA -> idMarca;
            case PromocionEntity.SERVICIO -> idServicio;
            default -> idEspecialidad;
        };
    }
}

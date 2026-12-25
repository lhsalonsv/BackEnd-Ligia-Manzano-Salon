package com.ligiamanzano.salon.promociones.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Entity
@Table(name = "tb_promocion_fechas")
@Getter
@Setter
public class PromocionFechaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_fecha")
    private Integer idFecha;

    @Column(name = "id_promocion", nullable = false)
    private Integer idPromocion;

    @Column(name = "desde", nullable = false)
    private LocalDate desde;

    @Column(name = "hasta")
    private LocalDate hasta;

    //los días van seguidos: "24" es martes y jueves, vacío es todos
    @Column(name = "dias", nullable = false, length = 7)
    private String dias;

    public List<Integer> listaDias() {
        return dias.chars().map(c -> c - '0').boxed().toList();
    }

    public boolean rige(LocalDate dia) {
        return !dia.isBefore(desde) && (hasta == null || !dia.isAfter(hasta))
                && (dias.isEmpty() || dias.indexOf('0' + dia.getDayOfWeek().getValue()) >= 0);
    }
}

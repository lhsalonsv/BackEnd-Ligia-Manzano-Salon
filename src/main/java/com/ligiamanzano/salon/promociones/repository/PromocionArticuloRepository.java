package com.ligiamanzano.salon.promociones.repository;

import com.ligiamanzano.salon.promociones.entity.PromocionArticuloEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PromocionArticuloRepository extends JpaRepository<PromocionArticuloEntity, Integer> {

    List<PromocionArticuloEntity> findByIdPromocionInOrderByIdPromocionArticulo(Collection<Integer> idsPromocion);
}

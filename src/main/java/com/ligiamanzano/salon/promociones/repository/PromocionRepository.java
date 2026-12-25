package com.ligiamanzano.salon.promociones.repository;

import com.ligiamanzano.salon.promociones.entity.PromocionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PromocionRepository extends JpaRepository<PromocionEntity, Integer> {

    List<PromocionEntity> findAllByOrderByIdPromocion();
}

package com.ligiamanzano.salon.caja.repository;

import com.ligiamanzano.salon.caja.entity.CajaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CajaRepository extends JpaRepository<CajaEntity, Integer> {

    Optional<CajaEntity> findFirstByEstado(String estado);
}

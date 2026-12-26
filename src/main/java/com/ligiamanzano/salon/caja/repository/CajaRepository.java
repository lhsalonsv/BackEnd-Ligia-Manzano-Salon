package com.ligiamanzano.salon.caja.repository;

import com.ligiamanzano.salon.caja.entity.CajaEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface CajaRepository extends JpaRepository<CajaEntity, Integer> {

    Optional<CajaEntity> findFirstByEstado(String estado);

    //si alguien la cierra a mano en ese momento, se espera y ya no aparece abierta
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CajaEntity c where c.estado = 'ABIERTA'")
    Optional<CajaEntity> bloquearAbierta();
}

package com.ligiamanzano.salon.promociones.repository;

import com.ligiamanzano.salon.promociones.entity.PromocionFechaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PromocionFechaRepository extends JpaRepository<PromocionFechaEntity, Integer> {

    List<PromocionFechaEntity> findByIdPromocionInOrderByDesdeAscIdFechaAsc(Collection<Integer> idsPromocion);

    Optional<PromocionFechaEntity> findByIdFechaAndIdPromocion(Integer idFecha, Integer idPromocion);
}

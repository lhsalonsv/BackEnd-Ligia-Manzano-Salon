package com.ligiamanzano.salon.agenda.repository;

import com.ligiamanzano.salon.agenda.entity.CitaServicioEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CitaServicioRepository extends JpaRepository<CitaServicioEntity, Integer> {

    List<CitaServicioEntity> findAllByIdCita(Integer idCita);
}

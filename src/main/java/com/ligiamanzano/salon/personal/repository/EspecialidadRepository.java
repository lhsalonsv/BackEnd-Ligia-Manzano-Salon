package com.ligiamanzano.salon.personal.repository;

import com.ligiamanzano.salon.personal.entity.EspecialidadEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface EspecialidadRepository extends JpaRepository<EspecialidadEntity, Integer> {

    long countByIdEspecialidadIn(Collection<Integer> ids);

    @Query(value = """
            select * from tb_especialidades
             where unaccent(lower(nombre_especialidad)) = unaccent(lower(:nombre))
             limit 1
            """, nativeQuery = true)
    Optional<EspecialidadEntity> buscarMismoNombre(@Param("nombre") String nombre);
}
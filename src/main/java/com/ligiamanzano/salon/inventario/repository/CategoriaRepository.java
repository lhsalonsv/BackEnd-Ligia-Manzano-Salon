package com.ligiamanzano.salon.inventario.repository;

import com.ligiamanzano.salon.inventario.entity.CategoriaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoriaRepository extends JpaRepository<CategoriaEntity, Integer> {

    List<CategoriaEntity> findAllByOrderByNombreCategoriaAsc();

    @Query(value = """
            select * from tb_categorias
             where unaccent(lower(nombre_categoria)) = unaccent(lower(:nombre))
             limit 1
            """, nativeQuery = true)
    Optional<CategoriaEntity> buscarMismoNombre(@Param("nombre") String nombre);
}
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
               and (cast(:excluir as integer) is null or id_categoria <> cast(:excluir as integer))
             limit 1
            """, nativeQuery = true)
    Optional<CategoriaEntity> buscarMismoNombre(@Param("nombre") String nombre, @Param("excluir") Integer excluir);

    @Query(value = "select count(*) from tb_productos where id_categoria = :id", nativeQuery = true)
    long productosQueLaUsan(@Param("id") int id);
}

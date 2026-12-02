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
               and (cast(:excluir as integer) is null or id_especialidad <> cast(:excluir as integer))
             limit 1
            """, nativeQuery = true)
    Optional<EspecialidadEntity> buscarMismoNombre(@Param("nombre") String nombre, @Param("excluir") Integer excluir);

    @Query(value = """
            select count(*) as total, count(*) filter (where not activo) as inactivos
              from tb_servicios where id_especialidad = :id
            """, nativeQuery = true)
    Uso serviciosQueLaUsan(@Param("id") int id);

    @Query(value = """
            select count(*) as total, count(*) filter (where not e.activo) as inactivos
              from tb_empleado_especialidad ee
              join tb_empleados e on e.id_empleado = ee.id_empleado
             where ee.id_especialidad = :id
            """, nativeQuery = true)
    Uso empleadosQueLaUsan(@Param("id") int id);

    interface Uso {
        long getTotal();
        long getInactivos();
    }
}

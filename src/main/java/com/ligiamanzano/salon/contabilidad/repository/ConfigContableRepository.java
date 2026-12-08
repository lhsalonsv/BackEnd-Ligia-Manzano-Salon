package com.ligiamanzano.salon.contabilidad.repository;

import com.ligiamanzano.salon.contabilidad.entity.ConfigContableEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ConfigContableRepository extends JpaRepository<ConfigContableEntity, Short> {

    @Query(value = """
            select e.key
              from tb_config_contable t, jsonb_each_text(to_jsonb(t)) e
             where left(e.key, 4) = 'cta_' and e.value = :codigo
             order by e.key
            """, nativeQuery = true)
    List<String> parametrosConCuenta(@Param("codigo") String codigo);
}

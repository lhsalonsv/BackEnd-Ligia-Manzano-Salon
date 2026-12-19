package com.ligiamanzano.salon;

import com.ligiamanzano.salon.security.Rol;
import com.ligiamanzano.salon.security.UsuarioAutenticado;
import com.ligiamanzano.salon.usuarios.entity.UsuarioEntity;
import com.ligiamanzano.salon.usuarios.repository.UsuarioRepository;
import com.ligiamanzano.salon.usuarios.service.SesionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EmpleadoBajaIT {

    @Autowired MockMvc mvc;
    @Autowired UsuarioRepository usuarios;
    @Autowired SesionService sesiones;
    @Autowired JdbcClient jdbc;

    String sufijo;

    @BeforeEach
    void preparar() {
        sufijo = String.valueOf(System.nanoTime() % 100000);
    }

    UsuarioEntity usuario(Rol rol, String nombre) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNombreUsuario("prueba.baja." + nombre + sufijo);
        u.setNombreCompleto("Prueba Baja");
        u.setContrasenaHash("sin-clave");
        u.setIdRol(rol.getId());
        u.setActivo(true);
        return usuarios.save(u);
    }

    Authentication sesion(UsuarioEntity u, Rol rol) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(u.getIdUsuario(), u.getNombreUsuario(), u.getNombreCompleto(), rol, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_" + rol.name())));
    }

    int empleado(Integer idUsuario) {
        return jdbc.sql("""
                        insert into tb_empleados (nombre_empleado, apellido, puesto, fecha_ingreso, sueldo_base_mensual,
                                                  nup_afp, afp_administradora, numero_isss, activo, id_usuario)
                        values ('Baja', :apellido, 'Recepcionista', date '2020-01-06', 408.80,
                                '123456789012', 'CRECER', '123456789', true, :usuario)
                        returning id_empleado
                        """)
                .param("apellido", "Prueba " + sufijo).param("usuario", idUsuario)
                .query(Integer.class).single();
    }

    String baja() {
        return "{ \"fechaBaja\": \"2026-01-05\" }";
    }

    @Test
    void laBajaDesactivaElUsuarioYCierraSusSesiones() throws Exception {
        Authentication admin = sesion(usuario(Rol.ADMINISTRADOR, "a"), Rol.ADMINISTRADOR);
        UsuarioEntity recepcion = usuario(Rol.RECEPCIONISTA, "r");
        sesiones.crear(recepcion, "127.0.0.1", "prueba");
        sesiones.crear(recepcion, "127.0.0.1", "prueba");
        int id = empleado(recepcion.getIdUsuario());

        mvc.perform(patch("/api/empleados/" + id + "/baja").with(authentication(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(baja()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));

        boolean activo = jdbc.sql("select activo from tb_usuarios where id_usuario = :id")
                .param("id", recepcion.getIdUsuario()).query(Boolean.class).single();
        assertThat(activo).isFalse();
        List<String> motivos = jdbc.sql("select coalesce(motivo_revocacion, 'ABIERTA') from tb_sesiones where id_usuario = :id")
                .param("id", recepcion.getIdUsuario()).query(String.class).list();
        assertThat(motivos).hasSize(2).containsOnly("DESACTIVADO");
    }

    @Test
    void laBajaSinUsuarioSigueFuncionando() throws Exception {
        Authentication admin = sesion(usuario(Rol.ADMINISTRADOR, "a"), Rol.ADMINISTRADOR);
        int id = empleado(null);

        mvc.perform(patch("/api/empleados/" + id + "/baja").with(authentication(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(baja()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
    }

    @Test
    void noSePuedeDarDeBajaAlEmpleadoDelPropioUsuario() throws Exception {
        UsuarioEntity yo = usuario(Rol.ADMINISTRADOR, "a");
        int id = empleado(yo.getIdUsuario());

        mvc.perform(patch("/api/empleados/" + id + "/baja").with(authentication(sesion(yo, Rol.ADMINISTRADOR)))
                        .contentType(MediaType.APPLICATION_JSON).content(baja()))
                .andExpect(status().isBadRequest());

        boolean activo = jdbc.sql("select activo from tb_empleados where id_empleado = :id")
                .param("id", id).query(Boolean.class).single();
        assertThat(activo).isTrue();
    }
}

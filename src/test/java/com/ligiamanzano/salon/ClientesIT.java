package com.ligiamanzano.salon;

import com.jayway.jsonpath.JsonPath;
import com.ligiamanzano.salon.security.Rol;
import com.ligiamanzano.salon.security.UsuarioAutenticado;
import com.ligiamanzano.salon.usuarios.entity.UsuarioEntity;
import com.ligiamanzano.salon.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ClientesIT {

    @Autowired MockMvc mvc;
    @Autowired UsuarioRepository usuarios;
    @Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc;

    String sufijo;

    @BeforeEach
    void preparar() {
        sufijo = String.valueOf(System.nanoTime() % 100000);
    }

    Authentication sesion(Rol rol) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNombreUsuario("prueba.cli" + rol.name().charAt(0) + sufijo);
        u.setNombreCompleto("Prueba Clientes");
        u.setContrasenaHash("sin-clave");
        u.setIdRol(rol.getId());
        u.setActivo(true);
        u = usuarios.save(u);
        return UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(u.getIdUsuario(), u.getNombreUsuario(), u.getNombreCompleto(), rol, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_" + rol.name())));
    }

    String clienta(String nombre) {
        return """
                { "nombre": "%s", "apellido": "Mostrador", "telefono": "7%03d-%04d", "correo": null,
                  "diaCumple": null, "mesCumple": null, "alergias": null, "tipoDocumento": null, "numDocumento": null,
                  "razonSocial": null, "nombreComercial": null, "nit": null, "nrc": null,
                  "codActividad": null, "idDistrito": null, "complemento": null }
                """.formatted(nombre + " " + sufijo, Integer.parseInt(sufijo) % 1000, Integer.parseInt(sufijo) % 10000);
    }

    ResultActions enviar(Authentication quien, MockHttpServletRequestBuilder peticion, String cuerpo) throws Exception {
        return mvc.perform(peticion.with(authentication(quien)).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    @Test
    void recepcionRegistraYEditaClientas() throws Exception {
        Authentication recepcion = sesion(Rol.RECEPCIONISTA);
        ResultActions r = enviar(recepcion, post("/api/clientes"), clienta("Valeria"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Valeria " + sufijo));
        int id = JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.idCliente");
        enviar(recepcion, put("/api/clientes/" + id), clienta("Valeria Sofía"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Valeria Sofía " + sufijo));
        enviar(sesion(Rol.ADMINISTRADOR), post("/api/clientes"), clienta("Andrea")).andExpect(status().isCreated());
    }

    @Test
    void contadorYAuditorSoloConsultan() throws Exception {
        int id = JsonPath.read(enviar(sesion(Rol.RECEPCIONISTA), post("/api/clientes"), clienta("Carmen"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.idCliente");
        for (Rol rol : List.of(Rol.CONTADOR, Rol.AUDITOR)) {
            Authentication quien = sesion(rol);
            mvc.perform(get("/api/clientes").with(authentication(quien))).andExpect(status().isOk());
            mvc.perform(get("/api/clientes/" + id).with(authentication(quien))).andExpect(status().isOk());
            enviar(quien, post("/api/clientes"), clienta("Otra")).andExpect(status().isForbidden());
            enviar(quien, put("/api/clientes/" + id), clienta("Carmen")).andExpect(status().isForbidden());
        }
    }

    @Test
    void elDuiTieneQueExistir() throws Exception {
        Authentication recepcion = sesion(Rol.RECEPCIONISTA);
        String conDui = clienta("Rocío").replace("\"tipoDocumento\": null, \"numDocumento\": null",
                "\"tipoDocumento\": \"13\", \"numDocumento\": \"%s\"");
        enviar(recepcion, post("/api/clientes"), conDui.formatted("21415455-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.numDocumento").value("Ese DUI no existe: revise el último dígito."));
        jdbc.sql("delete from tb_clientes where tipo_documento = '13' and num_documento = '21415455-4'").update();
        enviar(recepcion, post("/api/clientes"), conDui.formatted("21415455-4"))
                .andExpect(status().isCreated());
    }
}

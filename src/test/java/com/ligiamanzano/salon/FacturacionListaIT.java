package com.ligiamanzano.salon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FacturacionListaIT {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    String sufijo;
    int idUsuario;
    int idEmisor;
    int idVenta;
    int numero;
    int temprano;
    int tarde;
    int otroDia;
    int rechazado;
    int enContingencia;
    String codigoTarde;

    int insertar(String sql, Object... pares) {
        JdbcClient.StatementSpec s = jdbc.sql(sql);
        for (int i = 0; i < pares.length; i += 2) s = s.param((String) pares[i], pares[i + 1]);
        return s.query(Integer.class).single();
    }

    int dte(String fecha, String hora, String receptor, String estado, Integer idContingencia, UUID codigo) {
        numero++;
        return insertar("""
                insert into tb_dtes (id_venta, id_emisor, id_usuario, tipo_dte, version, ambiente, codigo_generacion, numero_control,
                                     fec_emi, hor_emi, receptor_nombre, total_gravada, total_iva, total_pagar, json_dte, estado,
                                     tipo_ingreso_renta, id_contingencia)
                values (:v, :e, :u, '01', 2, '00', :codigo, :numero, cast(:f as date), cast(:h as time), :r, 91.00, 10.47, 91.00,
                        '{}'::jsonb, :estado, 2, :c)
                returning id_dte
                """, "v", idVenta, "e", idEmisor, "u", idUsuario, "codigo", codigo,
                "numero", "DTE-01-M001P001-9%04d%010d".formatted(Integer.parseInt(sufijo) % 10000, numero),
                "f", fecha, "h", hora, "r", receptor, "estado", estado, "c", idContingencia);
    }

    @BeforeEach
    void preparar() {
        sufijo = String.valueOf(System.nanoTime() % 100000);
        idUsuario = insertar("""
                insert into tb_usuarios (nombre_usuario, nombre_completo, contrasena_hash, id_rol, activo)
                values (:n, 'Prueba DTE', 'sin-clave', 1, true) returning id_usuario
                """, "n", "prueba.dte" + sufijo);
        jdbc.sql("""
                insert into tb_emisores (nombre, nit, nrc, cod_actividad, tipo_establecimiento, id_distrito, complemento, telefono, correo,
                                         cod_estable, cod_punto_venta)
                select 'Emisor de prueba', '06140000000000', '1234567', '96020', '02', (select min(id_distrito) from tb_cat_distritos),
                       'Calle de prueba', '2222-2222', 'prueba@ejemplo.com', 'M001', 'P001'
                 where not exists (select 1 from tb_emisores where activo)
                """).update();
        idEmisor = jdbc.sql("select min(id_emisor) from tb_emisores where activo").query(Integer.class).single();
        int idCaja = insertar("insert into tb_cajas (id_usuario_apertura, fondo_inicial, estado) values (:u, 0, 'CERRADA') returning id_caja",
                "u", idUsuario);
        idVenta = insertar("insert into tb_ventas (id_caja, id_usuario, subtotal_sin_iva, iva, total) values (:c, :u, 80.53, 10.47, 91.00) returning id_venta",
                "c", idCaja, "u", idUsuario);

        temprano = dte("2099-05-10", "09:00:00", "Cármen Prueba " + sufijo, "PROCESADO", null, UUID.randomUUID());
        UUID codigo = UUID.randomUUID();
        codigoTarde = codigo.toString().toUpperCase();
        tarde = dte("2099-05-10", "14:04:10", null, "PROCESADO", null, codigo);
        otroDia = dte("2099-05-11", "10:00:00", "Otra " + sufijo, "PROCESADO", null, UUID.randomUUID());

        rechazado = dte("2099-05-09", "13:30:00", "Rechazada " + sufijo, "RECHAZADO", null, UUID.randomUUID());
        jdbc.sql("""
                insert into tb_dtes_transmisiones (id_dte, intento, servicio, enviado_en, http_status, estado, fh_procesamiento,
                                                   descripcion_msg, observaciones)
                values (:d, 1, 'RECEPCION', timestamptz '2099-05-09T13:31:38-06:00', 400, 'RECHAZADO',
                        timestamptz '2099-05-09T13:31:40-06:00', 'El correo del receptor no tiene un formato válido',
                        '["receptor.correo: formato inválido"]'::jsonb)
                """).param("d", rechazado).update();

        int idContingencia = insertar("""
                insert into tb_contingencias (id_emisor, codigo_generacion, f_inicio, h_inicio, f_fin, h_fin, tipo_contingencia,
                                              motivo_contingencia, nombre_responsable, tipo_doc_responsable, num_doc_responsable,
                                              estado, fh_recepcion)
                values (:e, :codigo, date '2099-05-10', time '13:20:00', date '2099-05-10', time '15:00:00', 1, null,
                        'Prueba', '13', '00000000-0', 'RECIBIDO', timestamptz '2099-05-10T15:10:00-06:00')
                returning id_contingencia
                """, "e", idEmisor, "codigo", UUID.randomUUID());
        enContingencia = dte("2099-05-10", "13:45:00", null, "CONTINGENCIA", idContingencia, UUID.randomUUID());

        jdbc.sql("""
                insert into tb_dtes_transmisiones (id_dte, intento, servicio, enviado_en, error)
                values (:d, 1, 'RECEPCION', timestamptz '2099-05-10T14:08:00-06:00', 'Sin respuesta de Hacienda')
                """).param("d", enContingencia).update();
    }

    @Test
    @WithMockUser(roles = "RECEPCIONISTA")
    void losDocumentosDelDia() throws Exception {
        String tardeJson = "$.documentos[?(@.idDte == " + tarde + ")]";
        mvc.perform(get("/api/dtes").param("fecha", "2099-05-10"))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fecha").value("2099-05-10"))
                .andExpect(jsonPath("$.desde").value("2099-05-10"))
                .andExpect(jsonPath("$.hasta").value("2099-05-10"))
                .andExpect(jsonPath("$.documentos", hasSize(3)))
                .andExpect(jsonPath("$.documentos[0].idDte").value(tarde))
                .andExpect(jsonPath("$.documentos[1].idDte").value(enContingencia))
                .andExpect(jsonPath("$.documentos[2].idDte").value(temprano))
                .andExpect(jsonPath(tardeJson + ".codigoGeneracion").value(contains(codigoTarde)))
                .andExpect(jsonPath(tardeJson + ".horEmi").value(contains("14:04:10")))
                .andExpect(jsonPath(tardeJson + ".receptorNombre").value(contains(nullValue())))
                .andExpect(jsonPath(tardeJson + ".totalPagar").value(contains(91.00)))
                .andExpect(jsonPath(tardeJson + ".idVenta").value(contains(idVenta)))
                .andExpect(jsonPath(tardeJson + ".tipoDte").value(contains("01")))
                .andExpect(jsonPath("$.documentos[?(@.idDte == " + otroDia + ")]").isEmpty())
                .andExpect(jsonPath("$.hacienda.enLinea").value(false))
                .andExpect(jsonPath("$.hacienda.ultimoIntento").value("2099-05-10T14:08:00-06:00"))
                .andExpect(jsonPath("$.hacienda.proximoIntento").value(nullValue()))
                .andExpect(jsonPath("$.contingencia.inicio").value("2099-05-10T13:20:00-06:00"))
                .andExpect(jsonPath("$.contingencia.fin").value("2099-05-10T15:00:00-06:00"))
                .andExpect(jsonPath("$.contingencia.tipoContingencia").value(1))
                .andExpect(jsonPath("$.contingencia.documentos").value(1))
                .andExpect(jsonPath("$.contingencia.total").value(91.00))
                .andExpect(jsonPath("$.contingencia.eventoRecibido").value("2099-05-10T15:10:00-06:00"))
                .andExpect(jsonPath("$.contingencia.venceEvento").value("2099-05-11T15:00:00-06:00"))
                .andExpect(jsonPath("$.contingencia.venceLote").value("2099-05-13T15:10:00-06:00"));
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    void losRechazadosSinCorregir() throws Exception {
        String r = "$.rechazados[?(@.idDte == " + rechazado + ")]";
        mvc.perform(get("/api/dtes").param("fecha", "2099-05-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(r + ".estado").value(contains("RECHAZADO")))
                .andExpect(jsonPath(r + ".fecEmi").value(contains("2099-05-09")))
                .andExpect(jsonPath(r + ".descripcionMsg").value(contains("El correo del receptor no tiene un formato válido")))
                .andExpect(jsonPath(r + ".observaciones[0]").value(contains("receptor.correo: formato inválido")))
                .andExpect(jsonPath(r + ".rechazadoEn").value(contains("2099-05-09T13:31:40-06:00")))
                .andExpect(jsonPath(r + ".corregirHasta").value(contains("2099-05-10T13:31:40-06:00")));
    }

    @Test
    @WithMockUser(roles = "RECEPCIONISTA")
    void losDocumentosDeVariosDias() throws Exception {
        mvc.perform(get("/api/dtes").param("desde", "2099-05-10").param("hasta", "2099-05-11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fecha").value(nullValue()))
                .andExpect(jsonPath("$.desde").value("2099-05-10"))
                .andExpect(jsonPath("$.hasta").value("2099-05-11"))
                .andExpect(jsonPath("$.documentos", hasSize(4)))
                .andExpect(jsonPath("$.documentos[0].idDte").value(otroDia))
                .andExpect(jsonPath("$.documentos[3].idDte").value(temprano))
                .andExpect(jsonPath("$.documentos[?(@.idDte == " + rechazado + ")]").isEmpty());
        mvc.perform(get("/api/dtes").param("desde", "2099-05-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.hasta").value("Elija la fecha final."));
        mvc.perform(get("/api/dtes").param("hasta", "2099-05-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.desde").value("Elija la fecha inicial."));
        mvc.perform(get("/api/dtes").param("desde", "2099-05-11").param("hasta", "2099-05-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.hasta").value("Tiene que ser igual o después de la fecha inicial."));
        mvc.perform(get("/api/dtes").param("desde", "2099-05-01").param("hasta", "2099-05-31"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/dtes").param("desde", "2099-05-01").param("hasta", "2099-06-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.hasta").value("El rango no puede pasar de 31 días."));
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void buscarDeCualquierDia() throws Exception {
        mvc.perform(get("/api/dtes").param("buscar", "carmen prueba " + sufijo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fecha").value(nullValue()))
                .andExpect(jsonPath("$.desde").value(nullValue()))
                .andExpect(jsonPath("$.hasta").value(nullValue()))
                .andExpect(jsonPath("$.documentos", hasSize(1)))
                .andExpect(jsonPath("$.documentos[0].idDte").value(temprano));
        mvc.perform(get("/api/dtes").param("buscar", codigoTarde.substring(0, 13).toLowerCase()))
                .andExpect(jsonPath("$.documentos[*].idDte", hasItem(tarde)));
        mvc.perform(get("/api/dtes").param("buscar", "ab"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.buscar").value("Escriba al menos 3 letras."));
    }
}

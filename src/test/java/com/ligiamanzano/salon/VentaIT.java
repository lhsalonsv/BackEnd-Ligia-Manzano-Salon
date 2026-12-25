package com.ligiamanzano.salon;

import com.jayway.jsonpath.JsonPath;
import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.facturacion.EsquemasDte;
import com.ligiamanzano.salon.facturacion.correo.EnvioCorreo;
import com.ligiamanzano.salon.facturacion.firma.FirmadorDte;
import com.ligiamanzano.salon.facturacion.hacienda.HaciendaClient;
import com.ligiamanzano.salon.facturacion.hacienda.RespuestaHacienda;
import com.ligiamanzano.salon.facturacion.service.DiasHabiles;
import com.ligiamanzano.salon.facturacion.service.ContingenciaService;
import com.ligiamanzano.salon.facturacion.service.DteConsultaService;
import com.ligiamanzano.salon.facturacion.service.DtePdfService;
import com.ligiamanzano.salon.facturacion.service.TransmisionService;
import com.ligiamanzano.salon.security.Rol;
import com.ligiamanzano.salon.security.UsuarioAutenticado;
import com.ligiamanzano.salon.usuarios.entity.UsuarioEntity;
import com.ligiamanzano.salon.usuarios.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.mockito.ArgumentCaptor;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VentaIT {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired UsuarioRepository usuarios;
    @Autowired EntityManager em;
    @MockitoBean HaciendaClient hacienda;
    @MockitoBean FirmadorDte firmador;
    @MockitoBean EnvioCorreo envio;
    @Autowired DtePdfService pdfs;
    @Autowired DteConsultaService dteConsulta;
    @Autowired TransmisionService transmision;
    @Autowired ContingenciaService contingencias;

    String sufijo;
    Authentication sesion;
    Authentication administradora;
    Authentication contador;
    Authentication auditor;
    int idUsuario;
    int idCaja;
    short efectivo;
    short tarjeta;
    int corte;
    int keratina;
    int idProducto;
    int idLote;
    int karla;
    int ligia;
    int baja;
    int conNit;
    int sinNit;
    int sinDireccion;
    int idCita;
    int idCancelada;

    int insertar(String sql, Object... pares) {
        JdbcClient.StatementSpec s = jdbc.sql(sql);
        for (int i = 0; i < pares.length; i += 2) s = s.param((String) pares[i], pares[i + 1]);
        return s.query(Integer.class).single();
    }

    static Authentication sesionDe(UsuarioEntity u, Rol rol) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(u.getIdUsuario(), u.getNombreUsuario(), u.getNombreCompleto(), rol, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_" + rol.name())));
    }

    @BeforeEach
    void preparar() {
        sufijo = String.valueOf(System.nanoTime() % 100000);
        jdbc.sql("update tb_cajas set estado = 'CERRADA', cerrada_en = now() where estado = 'ABIERTA'").update();
        jdbc.sql("update tb_parametros set valor = '10' where clave = 'COMISION_SERVICIO_PCT'").update();
        UsuarioEntity u = new UsuarioEntity();
        u.setNombreUsuario("prueba.pos" + sufijo);
        u.setNombreCompleto("Prueba POS");
        u.setContrasenaHash("sin-clave");
        u.setIdRol(Rol.RECEPCIONISTA.getId());
        u.setActivo(true);
        u = usuarios.save(u);
        idUsuario = u.getIdUsuario();
        contador = sesionDe(u, Rol.CONTADOR);
        auditor = sesionDe(u, Rol.AUDITOR);
        administradora = UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(u.getIdUsuario(), u.getNombreUsuario(), u.getNombreCompleto(), Rol.ADMINISTRADOR, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR")));
        sesion = UsernamePasswordAuthenticationToken.authenticated(
                new UsuarioAutenticado(u.getIdUsuario(), u.getNombreUsuario(), u.getNombreCompleto(), Rol.RECEPCIONISTA, false, UUID.randomUUID()),
                null, List.of(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA")));
        idCaja = insertar("insert into tb_cajas (id_usuario_apertura, fondo_inicial) values (:u, 50.00) returning id_caja", "u", u.getIdUsuario());
        efectivo = jdbc.sql("select id_forma_pago from tb_formas_pago where cod_forma_pago_mh = '01' limit 1").query(Short.class).single();
        tarjeta = jdbc.sql("select id_forma_pago from tb_formas_pago where cod_forma_pago_mh = '02' limit 1").query(Short.class).single();
        jdbc.sql("update tb_formas_pago set activo = true where id_forma_pago in (:f)").param("f", List.of(efectivo, tarjeta)).update();

        int esp = insertar("insert into tb_especialidades (nombre_especialidad) values (:n) returning id_especialidad", "n", "POS prueba " + sufijo);
        corte = insertar("insert into tb_servicios (nombre_servicio, id_especialidad, precio) values (:n, :e, 35.00) returning id_servicio",
                "n", "Corte POS " + sufijo, "e", esp);
        keratina = insertar("insert into tb_servicios (nombre_servicio, id_especialidad, precio, precio_desde) values (:n, :e, 60.00, true) returning id_servicio",
                "n", "Keratina POS " + sufijo, "e", esp);
        int marca = insertar("insert into tb_marcas (nombre_marca) values (:n) returning id_marca", "n", "Marca POS " + sufijo);
        int categoria = insertar("insert into tb_categorias (nombre_categoria) values (:n) returning id_categoria", "n", "Cat POS " + sufijo);
        idProducto = insertar("""
                insert into tb_productos (codigo, nombre_producto, id_marca, id_categoria, cod_unidad_medida, precio_venta, comision_fija)
                values (:c, :n, :m, :k, 59, 12.50, 2.00) returning id_producto
                """, "c", "POS-" + sufijo, "n", "Shampoo POS " + sufijo, "m", marca, "k", categoria);
        idLote = insertar("insert into tb_lotes (id_producto, costo_unitario, cantidad_inicial) values (:p, 6.80, 5) returning id_lote", "p", idProducto);
        jdbc.sql("update tb_lotes set cantidad_disponible = 5 where id_lote = :l").param("l", idLote).update();

        karla = empleada("Karla", true, null);
        ligia = empleada("Ligia", false, null);
        baja = empleada("Baja", true, "2026-01-02");
        conNit = insertar("""
                insert into tb_clientes (nombre, apellido, telefono, nit, nrc, razon_social, cod_actividad, id_distrito, complemento)
                values ('Empresa', :a, '2222-0000', '06141234567890', '123456', 'Empresa, S.A.', '96020',
                        (select min(id_distrito) from tb_cat_distritos), 'Calle de prueba 1') returning id_cliente
                """, "a", "POS " + sufijo);
        sinDireccion = insertar("""
                insert into tb_clientes (nombre, apellido, telefono, nit, nrc, razon_social)
                values ('Tienda', :a, '2222-0001', '06141234567891', '654321', 'Tienda, S.A.') returning id_cliente
                """, "a", "POS " + sufijo);
        sinNit = insertar("insert into tb_clientes (nombre, apellido, telefono) values ('Carmen', :a, '7000-0000') returning id_cliente", "a", "POS " + sufijo);
        jdbc.sql("""
                insert into tb_emisores (nombre, nit, nrc, cod_actividad, tipo_establecimiento, id_distrito, complemento, telefono, correo,
                                         cod_estable, cod_punto_venta)
                select 'Emisor de prueba', '06140000000000', '1234567', '96020', '02', (select min(id_distrito) from tb_cat_distritos),
                       'Calle de prueba', '2222-2222', 'prueba@ejemplo.com', 'M001', 'P001'
                 where not exists (select 1 from tb_emisores where activo)
                """).update();
        idCita = cita(sinNit, "2099-03-02T09:00:00-06:00", "AGENDADA");
        idCancelada = cita(sinNit, "2099-03-02T11:00:00-06:00", "CANCELADA");
    }

    int empleada(String nombre, boolean comision, String fechaBaja) {
        return jdbc.sql("""
                        insert into tb_empleados (nombre_empleado, apellido, puesto, fecha_ingreso, sueldo_base_mensual, recibe_comision, fecha_baja)
                        values (:n, 'POS', 'Estilista', date '2026-01-01', 400.00, :c, cast(:b as date)) returning id_empleado
                        """)
                .param("n", nombre + " " + sufijo).param("c", comision).param("b", fechaBaja)
                .query(Integer.class).single();
    }

    int cita(int idCliente, String inicio, String estado) {
        int id = insertar("insert into tb_citas (id_cliente) values (:c) returning id_cita", "c", idCliente);
        jdbc.sql("""
                insert into tb_cita_servicios (id_cita, id_servicio, inicio, fin)
                values (:c, :s, cast(:i as timestamptz), cast(:i as timestamptz) + interval '1 hour')
                """).param("c", id).param("s", corte).param("i", inicio).update();
        if (!"AGENDADA".equals(estado)) {
            jdbc.sql("update tb_citas set estado = :e where id_cita = :c").param("e", estado).param("c", id).update();
        }
        return id;
    }

    ResultActions cobrar(String json) throws Exception {
        ResultActions r = mvc.perform(post("/api/ventas").with(authentication(sesion)).contentType(MediaType.APPLICATION_JSON).content(json));
        em.clear();
        return r;
    }

    ResultActions cobrarSinDejarRastro(String json) throws Exception {
        em.flush();
        jdbc.sql("savepoint antes_del_error").update();
        ResultActions r = cobrar(json);
        jdbc.sql("rollback to savepoint antes_del_error").update();
        em.clear();
        return r;
    }

    static String venta(String tipo, Integer idCliente, Integer idCita, String descuento, String motivo, String lineas, String pagos) {
        return """
                { "tipoDte": "%s", "idCliente": %s, "idCita": %s, "descuento": %s, "motivoDescuento": %s,
                  "detalle": [ %s ], "pagos": [ %s ] }
                """.formatted(tipo, idCliente, idCita, descuento, motivo == null ? "null" : "\"" + motivo + "\"", lineas, pagos);
    }

    static String servicio(int id, String precio, Integer idEmpleado) {
        return "{ \"idServicio\": %d, \"cantidad\": 1, \"precioUnitario\": %s, \"idEmpleado\": %s }".formatted(id, precio, idEmpleado);
    }

    static String producto(int id, int cantidad, String precio, Integer idEmpleado) {
        return "{ \"idProducto\": %d, \"cantidad\": %d, \"precioUnitario\": %s, \"idEmpleado\": %s }".formatted(id, cantidad, precio, idEmpleado);
    }

    static final String BANCO = "1101030101";

    static String pago(short forma, String monto, String referencia, String recibido) {
        return pago(forma, monto, referencia, recibido, referencia == null ? null : BANCO);
    }

    static String pago(short forma, String monto, String referencia, String recibido, String banco) {
        return "{ \"idFormaPago\": %d, \"monto\": %s, \"referencia\": %s, \"montoRecibido\": %s, \"codigoCuentaBanco\": %s }"
                .formatted(forma, monto, referencia == null ? "null" : "\"" + referencia + "\"", recibido,
                        banco == null ? "null" : "\"" + banco + "\"");
    }

    void cumpleElEsquema(int idVenta) throws Exception {
        String json = jdbc.sql("select json_dte::text from tb_dtes where id_venta = :v").param("v", idVenta).query(String.class).single();
        assertEquals("", EsquemasDte.errores(json), json);
    }

    ResultActions detalle(int idDte) throws Exception {
        return mvc.perform(get("/api/dtes/" + idDte).with(authentication(sesion)));
    }

    int cobrarYDarElDte(String json) throws Exception {
        int idVenta = JsonPath.read(cobrar(json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.idVenta");
        return (int) contar("select id_dte::bigint from tb_dtes where id_venta = :v", "v", idVenta);
    }

    void sellar(int idDte) {
        jdbc.sql("""
                update tb_dtes set estado = 'PROCESADO', sello_recibido = rpad('2026SELLODEPRUEBA' || id_dte, 40, '0'), fh_procesamiento = now(),
                                   dte_firmado = 'firma.de.prueba'
                 where id_dte = :d
                """).param("d", idDte).update();
    }

    ResultActions notaCredito(int idDte, Authentication quien, String json) throws Exception {
        ResultActions r = mvc.perform(post("/api/dtes/" + idDte + "/nota-credito").with(authentication(quien))
                .contentType(MediaType.APPLICATION_JSON).content(json));
        em.clear();
        return r;
    }

    static String nc(String motivo, String lineas, Short forma, String referencia) {
        return """
                { "motivo": %s, "lineas": [ %s ], "reembolso": %s }
                """.formatted(motivo == null ? "null" : "\"" + motivo + "\"", lineas,
                forma == null ? "null" : "{ \"idFormaPago\": %d, \"referencia\": %s }".formatted(forma,
                        referencia == null ? "null" : "\"" + referencia + "\""));
    }

    static String lineaNc(int idDetalleVenta, int cantidad) {
        return "{ \"idDetalleVenta\": %d, \"cantidad\": %d }".formatted(idDetalleVenta, cantidad);
    }

    List<Integer> lineasDe(int idDte) {
        return jdbc.sql("select id_detalle_venta from tb_detalle_ventas d join tb_dtes t on t.id_venta = d.id_venta "
                + "where t.id_dte = :d order by id_detalle_venta").param("d", idDte).query(Integer.class).list();
    }

    static String sello(int idDte) {
        String s = "2026SELLODEPRUEBA" + idDte;
        return s + "0".repeat(40 - s.length());
    }

    static RespuestaHacienda procesado(String sello) {
        return new RespuestaHacienda(200, "PROCESADO", sello, OffsetDateTime.now(), "10", "001", "RECIBIDO", List.of());
    }

    static RespuestaHacienda rechazado(String mensaje, String observacion) {
        return new RespuestaHacienda(200, "RECHAZADO", null, OffsetDateTime.now(), "99", "004", mensaje, List.of(observacion));
    }

    String prepararAnulacion() {
        String dui = String.format("9%07d-1", Integer.parseInt(sufijo));
        jdbc.sql("update tb_empleados set id_usuario = :u, dui = :d where id_empleado = :e")
                .param("u", idUsuario).param("d", dui).param("e", karla).update();
        jdbc.sql("update tb_emisores set cod_estable_mh = '0001', cod_punto_venta_mh = '0001' where activo").update();
        when(hacienda.conectado()).thenReturn(true);
        return dui;
    }

    ResultActions invalidar(int idDte, Authentication quien, String json) throws Exception {
        ResultActions r = mvc.perform(post("/api/dtes/" + idDte + "/invalidar").with(authentication(quien))
                .contentType(MediaType.APPLICATION_JSON).content(json));
        em.clear();
        return r;
    }

    static String invalidacion(int tipo, String motivo, Integer idClienteReemplazo, String reembolsos) {
        return """
                { "tipoAnulacion": %d, "motivo": "%s",
                  "solicitante": { "nombre": "Carmen Aguilar", "tipoDocumento": "13", "numDocumento": "00000001-8" },
                  "idClienteReemplazo": %s, "reembolsos": [ %s ] }
                """.formatted(tipo, motivo, idClienteReemplazo, reembolsos);
    }

    static String reembolso(short forma, String monto, String referencia) {
        return "{ \"idFormaPago\": %d, \"monto\": %s, \"referencia\": %s }"
                .formatted(forma, monto, referencia == null ? "null" : "\"" + referencia + "\"");
    }

    String eventoMasReciente(int idDte) {
        return jdbc.sql("select json_evento::text from tb_dtes_invalidaciones where id_dte = :d order by id_dte_invalidacion desc limit 1")
                .param("d", idDte).query(String.class).single();
    }

    long contar(String sql, Object... pares) {
        JdbcClient.StatementSpec s = jdbc.sql(sql);
        for (int i = 0; i < pares.length; i += 2) s = s.param((String) pares[i], pares[i + 1]);
        return s.query(Long.class).single();
    }

    @Test
    void cobrarUnaFactura() throws Exception {
        String json = venta("01", null, null, "5.00", "Clienta frecuente",
                servicio(corte, "35.00", karla) + ", " + producto(idProducto, 2, "12.50", karla),
                pago(tarjeta, "50.00", "004512", null) + ", " + pago(efectivo, "5.00", null, "10.00"));
        int idVenta = JsonPath.read(cobrar(json)
                .andDo(print())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoDte").value("01"))
                .andExpect(jsonPath("$.subtotalSinIva").value(48.67))
                .andExpect(jsonPath("$.iva").value(6.33))
                .andExpect(jsonPath("$.descuento").value(5.00))
                .andExpect(jsonPath("$.total").value(55.00))
                .andExpect(jsonPath("$.cambio").value(5.00))
                .andExpect(jsonPath("$.dte.idDte").isNumber())
                .andExpect(jsonPath("$.dte.tipoDte").value("01"))
                .andExpect(jsonPath("$.dte.numeroControl").value(matchesPattern("DTE-01-[MBSP]\\d{3}P\\d{3}-\\d{15}")))
                .andExpect(jsonPath("$.dte.codigoGeneracion").value(matchesPattern("[0-9A-F]{8}-[0-9A-F]{4}-4[0-9A-F]{3}-[0-9A-F]{4}-[0-9A-F]{12}")))
                .andExpect(jsonPath("$.dte.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.dte.selloRecibido").value(nullValue()))
                .andReturn().getResponse().getContentAsString(), "$.idVenta");
        Map<String, Object> dte = jdbc.sql("""
                        select estado, total_gravada, total_iva, total_pagar, receptor_nombre,
                               json_dte->'identificacion'->>'version' as j_version,
                               json_dte->'identificacion'->>'tipoMoneda' as j_moneda,
                               json_dte->'emisor'->>'codActividad' as j_actividad,
                               json_dte->'receptor'->>'nombre' as j_receptor,
                               json_dte->'cuerpoDocumento'->0->>'tipoItem' as c0_tipo,
                               json_dte->'cuerpoDocumento'->0->>'uniMedida' as c0_unidad,
                               json_dte->'cuerpoDocumento'->0->>'montoDescu' as c0_descu,
                               json_dte->'cuerpoDocumento'->0->>'ventaGravada' as c0_gravada,
                               json_dte->'cuerpoDocumento'->0->>'ivaItem' as c0_iva,
                               json_dte->'cuerpoDocumento'->1->>'tipoItem' as c1_tipo,
                               json_dte->'cuerpoDocumento'->1->>'codigo' as c1_codigo,
                               json_dte->'cuerpoDocumento'->1->>'precioUni' as c1_precio,
                               json_dte->'cuerpoDocumento'->1->>'ventaGravada' as c1_gravada,
                               json_dte->'resumen'->>'totalGravada' as r_gravada,
                               json_dte->'resumen'->>'totalDescu' as r_descu,
                               json_dte->'resumen'->>'totalIva' as r_iva,
                               json_dte->'resumen'->>'totalPagar' as r_pagar,
                               json_dte->'resumen'->>'totalLetras' as r_letras,
                               jsonb_typeof(json_dte->'resumen'->'tributos') as r_tributos,
                               jsonb_typeof(json_dte->'receptor') as j_receptor_tipo,
                               (select string_agg(k, ',' order by k collate "C") from jsonb_object_keys(json_dte) k) as llaves,
                               (select string_agg(k, ',' order by k collate "C") from jsonb_object_keys(json_dte->'emisor') k) as llaves_emisor,
                               (select string_agg(k, ',' order by k collate "C") from jsonb_object_keys(json_dte->'resumen') k) as llaves_resumen,
                               (select string_agg(k, ',' order by k collate "C") from jsonb_object_keys(json_dte->'cuerpoDocumento'->0) k) as llaves_item,
                               json_dte->'resumen'->'pagos'->0->>'codigo' as p0_codigo,
                               json_dte->'resumen'->'pagos'->0->>'referencia' as p0_ref,
                               json_dte->'resumen'->'pagos'->1->>'codigo' as p1_codigo
                          from tb_dtes where id_venta = :v
                        """).param("v", idVenta).query().singleRow();
        assertEquals("PENDIENTE", dte.get("estado"));
        assertEquals("55.00", dte.get("total_gravada").toString());
        assertEquals("6.33", dte.get("total_iva").toString());
        assertEquals("55.00", dte.get("total_pagar").toString());
        assertEquals(null, dte.get("receptor_nombre"));
        assertEquals("2", dte.get("j_version"));
        assertEquals("USD", dte.get("j_moneda"));
        assertEquals("96020", dte.get("j_actividad"));
        assertEquals(null, dte.get("j_receptor"));
        assertEquals("null", dte.get("j_receptor_tipo"));
        assertEquals("apendice,cuerpoDocumento,documentoRelacionado,emisor,identificacion,otrosDocumentos,receptor,resumen,ventaTercero",
                dte.get("llaves"));
        assertEquals("codActividad,codEstable,codPuntoVenta,correo,descActividad,direccion,nit,nombre,nombreComercial,nrc,telefono",
                dte.get("llaves_emisor"));
        assertEquals("condicionOperacion,descuExenta,descuGravada,descuNoSuj,ivaRete,montoTotalOperacion,numPagoElectronico,observaciones,"
                + "pagos,porcentajeDescuento,saldoFavor,subTotal,subTotalVentas,totalDescu,totalExenta,totalGravada,totalIva,totalLetras,"
                + "totalNoGravado,totalNoSuj,totalPagar,tributos", dte.get("llaves_resumen"));
        assertEquals("cantidad,codTributo,codigo,descripcion,ivaItem,montoDescu,noGravado,numItem,numeroDocumento,precioUni,psv,"
                + "tipoItem,tributos,uniMedida,ventaExenta,ventaGravada,ventaNoSuj", dte.get("llaves_item"));
        assertEquals("2", dte.get("c0_tipo"));
        assertEquals("99", dte.get("c0_unidad"));
        assertEquals("2.92", dte.get("c0_descu"));
        assertEquals("32.08", dte.get("c0_gravada"));
        assertEquals("3.69", dte.get("c0_iva"));
        assertEquals("1", dte.get("c1_tipo"));
        assertEquals("POS-" + sufijo, dte.get("c1_codigo"));
        assertEquals("12.50", dte.get("c1_precio"));
        assertEquals("22.92", dte.get("c1_gravada"));
        assertEquals("55.00", dte.get("r_gravada"));
        assertEquals("5.00", dte.get("r_descu"));
        assertEquals("6.33", dte.get("r_iva"));
        assertEquals("55.00", dte.get("r_pagar"));
        assertEquals("CINCUENTA Y CINCO 00/100 USD", dte.get("r_letras"));
        assertEquals("null", dte.get("r_tributos"));
        assertEquals("02", dte.get("p0_codigo"));
        assertEquals("004512", dte.get("p0_ref"));
        assertEquals("01", dte.get("p1_codigo"));
        cumpleElEsquema(idVenta);

        Map<String, Object> v = jdbc.sql("select id_caja, total, descuento, motivo_descuento, estado from tb_ventas where id_venta = :v")
                .param("v", idVenta).query().singleRow();
        assertEquals(idCaja, v.get("id_caja"));
        assertEquals("55.00", v.get("total").toString());
        assertEquals("Clienta frecuente", v.get("motivo_descuento"));
        assertEquals("COBRADA", v.get("estado"));
        List<Map<String, Object>> lineas = jdbc.sql("""
                        select descripcion, cod_unidad_medida, descuento, subtotal_sin_iva, iva, costo_peps
                          from tb_detalle_ventas where id_venta = :v order by id_detalle_venta
                        """).param("v", idVenta).query().listOfRows();
        assertEquals("Corte POS " + sufijo, lineas.get(0).get("descripcion"));
        assertEquals(99, ((Number) lineas.get(0).get("cod_unidad_medida")).intValue());
        assertEquals("2.92", lineas.get(0).get("descuento").toString());
        assertEquals("28.39", lineas.get(0).get("subtotal_sin_iva").toString());
        assertEquals(null, lineas.get(0).get("costo_peps"));
        assertEquals("2.08", lineas.get(1).get("descuento").toString());
        assertEquals("13.60", lineas.get(1).get("costo_peps").toString());
        assertEquals(3, contar("select cantidad_disponible::bigint from tb_lotes where id_lote = :l", "l", idLote));
        assertEquals(1, contar("""
                select count(*) from tb_movimientos_inventario m join tb_detalle_ventas d on d.id_detalle_venta = m.id_detalle_venta
                 where d.id_venta = :v and m.tipo = 'SALIDA_VENTA' and m.cantidad = -2
                """, "v", idVenta));
        List<String> comisiones = jdbc.sql("""
                        select c.tipo || ' ' || c.monto from tb_comisiones c join tb_detalle_ventas d on d.id_detalle_venta = c.id_detalle_venta
                         where d.id_venta = :v and c.motivo = 'VENTA' order by c.id_comision
                        """).param("v", idVenta).query(String.class).list();
        assertEquals(List.of("SERVICIO 2.84", "PRODUCTO 4.00"), comisiones);
        assertEquals("5.00", jdbc.sql("select cambio from tb_pagos where id_venta = :v and monto_recibido is not null")
                .param("v", idVenta).query(String.class).single());
        assertEquals(1, contar("select count(*) from tb_bitacora where modulo = 'VENTAS' and accion = 'COBRAR' and entidad_id = :v",
                "v", String.valueOf(idVenta)));
        mvc.perform(get("/api/cajas/actual").with(authentication(sesion)))
                .andExpect(jsonPath("$.caja.totalVentas").value(55.00))
                .andExpect(jsonPath("$.caja.efectivoEsperado").value(55.00));
    }

    @Test
    void creditoFiscalConPrecioDesdeYSinComision() throws Exception {
        int idVenta = JsonPath.read(cobrar(venta("03", conNit, null, "0", null,
                        servicio(keratina, "75.00", ligia), pago(efectivo, "75.00", null, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoDte").value("03"))
                .andExpect(jsonPath("$.subtotalSinIva").value(66.37))
                .andExpect(jsonPath("$.iva").value(8.63))
                .andExpect(jsonPath("$.total").value(75.00))
                .andExpect(jsonPath("$.cambio").value(0.00))
                .andReturn().getResponse().getContentAsString(), "$.idVenta");
        assertEquals(0, contar("""
                select count(*) from tb_comisiones c join tb_detalle_ventas d on d.id_detalle_venta = c.id_detalle_venta where d.id_venta = :v
                """, "v", idVenta));
        Map<String, Object> dte = jdbc.sql("""
                        select version, receptor_num_documento, receptor_nrc, receptor_nombre, total_gravada, total_iva,
                               json_dte->'receptor'->>'nit' as j_nit,
                               json_dte->'receptor'->>'nombre' as j_nombre,
                               json_dte->'receptor'->>'codActividad' as j_actividad,
                               json_dte->'receptor'->'direccion'->>'complemento' as j_complemento,
                               json_dte->'cuerpoDocumento'->0->>'precioUni' as c0_precio,
                               json_dte->'cuerpoDocumento'->0->>'ventaGravada' as c0_gravada,
                               json_dte->'cuerpoDocumento'->0->'tributos'->>0 as c0_tributo,
                               (json_dte->'cuerpoDocumento'->0->'ivaItem') is not null as c0_tiene_iva,
                               json_dte->'resumen'->'tributos'->0->>'codigo' as r_codigo,
                               json_dte->'resumen'->'tributos'->0->>'valor' as r_iva,
                               json_dte->'resumen'->>'montoTotalOperacion' as r_operacion,
                               json_dte->'resumen'->>'totalLetras' as r_letras,
                               (select string_agg(k, ',' order by k collate "C") from jsonb_object_keys(json_dte->'receptor') k) as llaves_receptor,
                               (select string_agg(k, ',' order by k collate "C") from jsonb_object_keys(json_dte->'resumen') k) as llaves_resumen,
                               (select string_agg(k, ',' order by k collate "C") from jsonb_object_keys(json_dte->'cuerpoDocumento'->0) k) as llaves_item
                          from tb_dtes where id_venta = :v
                        """).param("v", idVenta).query().singleRow();
        assertEquals("codActividad,correo,descActividad,direccion,nit,nombre,nombreComercial,nrc,telefono", dte.get("llaves_receptor"));
        assertEquals("condicionOperacion,descuExenta,descuGravada,descuNoSuj,ivaPerci,ivaRete,montoTotalOperacion,numPagoElectronico,"
                + "observaciones,pagos,porcentajeDescuento,saldoFavor,subTotal,subTotalVentas,totalDescu,totalExenta,totalGravada,"
                + "totalLetras,totalNoGravado,totalNoSuj,totalPagar,tributos", dte.get("llaves_resumen"));
        assertEquals("cantidad,codTributo,codigo,descripcion,montoDescu,noGravado,numItem,numeroDocumento,precioUni,psv,"
                + "tipoItem,tributos,uniMedida,ventaExenta,ventaGravada,ventaNoSuj", dte.get("llaves_item"));
        assertEquals(4, ((Number) dte.get("version")).intValue());
        assertEquals("06141234567890", dte.get("receptor_num_documento"));
        assertEquals("123456", dte.get("receptor_nrc"));
        assertEquals("Empresa, S.A.", dte.get("receptor_nombre"));
        assertEquals("66.37", dte.get("total_gravada").toString());
        assertEquals("8.63", dte.get("total_iva").toString());
        assertEquals("06141234567890", dte.get("j_nit"));
        assertEquals("Empresa, S.A.", dte.get("j_nombre"));
        assertEquals("66.37", dte.get("c0_precio"));
        assertEquals("66.37", dte.get("c0_gravada"));
        assertEquals("20", dte.get("c0_tributo"));
        assertEquals(false, dte.get("c0_tiene_iva"));
        assertEquals("20", dte.get("r_codigo"));
        assertEquals("8.63", dte.get("r_iva"));
        assertEquals("75.00", dte.get("r_operacion"));
        assertEquals("SETENTA Y CINCO 00/100 USD", dte.get("r_letras"));
        assertEquals("96020", dte.get("j_actividad"));
        assertEquals("Calle de prueba 1", dte.get("j_complemento"));
        cumpleElEsquema(idVenta);
    }

    @Test
    void cobrarUnaCita() throws Exception {
        String json = venta("01", sinNit, idCita, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null));
        int idVenta = JsonPath.read(cobrar(json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.idVenta");
        assertEquals("ATENDIDA", jdbc.sql("select estado from tb_citas where id_cita = :c").param("c", idCita).query(String.class).single());
        assertEquals(idCita, contar("select id_cita::bigint from tb_ventas where id_venta = :v", "v", idVenta));
        cumpleElEsquema(idVenta);
        cobrar(json)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CITA_COBRADA"));
        cobrar(venta("01", sinNit, idCancelada, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"))
                .andExpect(jsonPath("$.mensaje").value("La cita está cancelada: no se puede cobrar."));
    }

    @Test
    void lasReglasDelCobro() throws Exception {
        String corte35 = servicio(corte, "35.00", karla);
        String efectivo35 = pago(efectivo, "35.00", null, null);
        cobrar("{ }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.tipoDte").value("Elija factura (01) o crédito fiscal (03)."))
                .andExpect(jsonPath("$.campos.lineas").value("Agregue al menos una línea."))
                .andExpect(jsonPath("$.campos.pagos").value("Agregue al menos un pago."));
        cobrar(venta("01", null, null, "0", null, servicio(corte, "30.00", karla), efectivo35))
                .andExpect(jsonPath("$.campos.lineas").value("La línea 1: el precio de Corte POS " + sufijo + " es $35.00."));
        cobrar(venta("01", null, null, "0", null, servicio(keratina, "50.00", karla), efectivo35))
                .andExpect(jsonPath("$.campos.lineas").value("La línea 1: el precio de Keratina POS " + sufijo + " es desde $60.00: no puede ser menor."));
        cobrar(venta("01", null, null, "0", null, servicio(corte, "35.00", null) + ", " + servicio(corte, "35.00", baja), efectivo35))
                .andExpect(jsonPath("$.campos.empleado-0").value("Elija quién lo hizo o lo vendió."))
                .andExpect(jsonPath("$.campos.empleado-1").value("Baja " + sufijo + " ya no trabaja en el salón."));
        cobrar(venta("01", null, null, "5.00", null, corte35, pago(efectivo, "30.00", null, null)))
                .andExpect(jsonPath("$.campos.motivoDescuento").value("Escriba el motivo del descuento."));
        cobrar(venta("01", null, null, "100.00", "Mucho", corte35, efectivo35))
                .andExpect(jsonPath("$.campos.descuento").value("No puede pasar de $35.00."));
        cobrar(venta("01", null, null, "0", null, producto(idProducto, 1, "12.50", null).replace("\"cantidad\": 1", "\"cantidad\": 1.5"),
                pago(efectivo, "12.50", null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.lineas").value("La línea 1: la cantidad tiene que ser un número entero."));
        cobrar(venta("01", null, null, "0", null, corte35, pago(efectivo, "30.00", null, null)))
                .andExpect(jsonPath("$.campos.pagos").value("Los pagos suman $30.00 y el total es $35.00."));
        cobrar(venta("01", null, null, "0", null, corte35, pago(tarjeta, "35.00", null, null)))
                .andExpect(jsonPath("$.campos.pago-0").value(startsWith("Escriba la referencia")));
        cobrar(venta("01", null, null, "0", null, corte35, pago(tarjeta, "35.00", "004512", null, null)))
                .andExpect(jsonPath("$.campos.pago-0").value("Elija el banco del voucher o de la transferencia."));
        cobrar(venta("01", null, null, "0", null, corte35, pago(tarjeta, "35.00", "004512", null, "11010301")))
                .andExpect(jsonPath("$.campos.pago-0").value("Elija el banco del voucher o de la transferencia."));
        cobrar(venta("01", null, null, "0", null, corte35, pago(tarjeta, "35.00", "1", "40.00")))
                .andExpect(jsonPath("$.campos.pago-0").value("Solo el efectivo lleva monto recibido."));
        cobrar(venta("01", null, null, "0", null, corte35, pago(efectivo, "35.00", null, "20.00")))
                .andExpect(jsonPath("$.campos.pago-0").value("Lo recibido no alcanza para $35.00."));
        cobrar(venta("03", null, null, "0", null, corte35, efectivo35))
                .andExpect(jsonPath("$.campos.cliente").value("El crédito fiscal necesita una clienta con sus datos fiscales."));
        cobrar(venta("03", sinNit, null, "0", null, corte35, efectivo35))
                .andExpect(jsonPath("$.campos.cliente").value(
                        "Carmen no tiene razón social, NIT, NRC, actividad económica, distrito y dirección: complételos en Clientes."));
        cobrar(venta("03", sinDireccion, null, "0", null, corte35, efectivo35))
                .andExpect(jsonPath("$.campos.cliente").value("Tienda no tiene actividad económica, distrito y dirección: complételos en Clientes."));
        int duiMalo = insertar("""
                insert into tb_clientes (nombre, apellido, telefono, tipo_documento, num_documento)
                values ('Julia', :a, '7000-0001', '13', '87654321-5') returning id_cliente
                """, "a", "POS " + sufijo);
        cobrar(venta("01", duiMalo, null, "0", null, corte35, efectivo35))
                .andExpect(jsonPath("$.campos.cliente").value("El DUI 87654321-5 de Julia no existe: corríjalo en Clientes antes de cobrar."));
        assertEquals(0, contar("select count(*) from tb_ventas where id_caja = :c", "c", idCaja));
    }

    @Test
    void sinExistenciaNoSeGuardaNada() throws Exception {
        cobrarSinDejarRastro(venta("01", null, null, "0", null, producto(idProducto, 6, "12.50", karla), pago(efectivo, "75.00", null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("STOCK_INSUFICIENTE"))
                .andExpect(jsonPath("$.mensaje").value("De Shampoo POS " + sufijo + " solo quedan 5 unidades."));
        assertEquals(0, contar("select count(*) from tb_ventas where id_caja = :c", "c", idCaja));
        assertEquals(5, contar("select cantidad_disponible::bigint from tb_lotes where id_lote = :l", "l", idLote));
    }

    @Test
    void elCorrelativoEsUnoSoloParaFacturasYCreditos() throws Exception {
        String factura = JsonPath.read(cobrar(venta("01", null, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.dte.numeroControl");
        String credito = JsonPath.read(cobrar(venta("03", conNit, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.dte.numeroControl");
        assertEquals(factura.substring(0, 16).replace("DTE-01-", "DTE-03-"), credito.substring(0, 16));
        assertEquals(Long.parseLong(factura.substring(16)) + 1, Long.parseLong(credito.substring(16)));
    }

    @Test
    void sinEmisorNoSeCobra() throws Exception {
        jdbc.sql("update tb_emisores set activo = false").update();
        cobrar(venta("01", null, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("EMISOR_FALTANTE"));
        assertEquals(0, contar("select count(*) from tb_ventas where id_caja = :c", "c", idCaja));
    }

    @Test
    void sinCajaAbiertaNoSeCobra() throws Exception {
        jdbc.sql("update tb_cajas set estado = 'CERRADA', cerrada_en = now() where id_caja = :c").param("c", idCaja).update();
        cobrar(venta("01", null, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAJA_CERRADA"));
    }

    @Test
    void elDetalleDeUnaFactura() throws Exception {
        jdbc.sql("update tb_servicios set codigo = :c where id_servicio = :s").param("c", "CPOS-" + sufijo).param("s", corte).update();
        int idDte = cobrarYDarElDte(venta("01", null, null, "0", null,
                servicio(corte, "35.00", karla) + ", " + producto(idProducto, 2, "12.50", karla), pago(efectivo, "60.00", null, null)));
        mvc.perform(put("/api/productos/" + idProducto).with(authentication(administradora)).contentType(MediaType.APPLICATION_JSON)
                        .content(jdbc.sql("""
                                select json_build_object('nombreProducto', nombre_producto, 'codigo', 'OTRO-' || :s, 'descripcion', null,
                                       'idMarca', id_marca, 'idCategoria', id_categoria, 'codUnidadMedida', cod_unidad_medida,
                                       'precioVenta', precio_venta, 'comisionFija', comision_fija, 'stockMinimo', 0, 'activo', true)::text
                                  from tb_productos where id_producto = :p
                                """).param("s", sufijo).param("p", idProducto).query(String.class).single()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.codigo").value("Ya se vendió: el código no se puede cambiar porque va en sus facturas."));
        String numero = jdbc.sql("select numero_control from tb_dtes where id_dte = :d").param("d", idDte).query(String.class).single();
        detalle(idDte)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idDte").value(idDte))
                .andExpect(jsonPath("$.tipoDte").value("01"))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.cobradoPor").value("Prueba POS"))
                .andExpect(jsonPath("$.totalPagar").value(60.00))
                .andExpect(jsonPath("$.lineas.length()").value(2))
                .andExpect(jsonPath("$.json.cuerpoDocumento[0].codigo").value("CPOS-" + sufijo))
                .andExpect(jsonPath("$.json.cuerpoDocumento[1].codigo").value("POS-" + sufijo))
                .andExpect(jsonPath("$.lineas[0].tipo").value("SERVICIO"))
                .andExpect(jsonPath("$.lineas[0].descripcion").value("Corte POS " + sufijo))
                .andExpect(jsonPath("$.lineas[0].venta").value(35.00))
                .andExpect(jsonPath("$.lineas[0].empleado").value("Karla " + sufijo + " POS"))
                .andExpect(jsonPath("$.lineas[1].tipo").value("PRODUCTO"))
                .andExpect(jsonPath("$.lineas[1].cantidad").value(2))
                .andExpect(jsonPath("$.lineas[1].acreditada").value(0))
                .andExpect(jsonPath("$.pagos.length()").value(1))
                .andExpect(jsonPath("$.pagos[0].idFormaPago").value((int) efectivo))
                .andExpect(jsonPath("$.pagos[0].monto").value(60.00))
                .andExpect(jsonPath("$.anulacion.hasta").value(nullValue()))
                .andExpect(jsonPath("$.anulacion.bloqueo").value("SIN_SELLO"))
                .andExpect(jsonPath("$.notaCredito").value(nullValue()))
                .andExpect(jsonPath("$.notasCredito.length()").value(0))
                .andExpect(jsonPath("$.invalidacion").value(nullValue()))
                .andExpect(jsonPath("$.responsable").value(nullValue()))
                .andExpect(jsonPath("$.ubicacion.emisor").value(containsString(", ")))
                .andExpect(jsonPath("$.ubicacion.receptor").value(nullValue()))
                .andExpect(jsonPath("$.json.identificacion.numeroControl").value(numero))
                .andExpect(jsonPath("$.json.receptor").value(nullValue()))
                .andExpect(jsonPath("$.json.firmaElectronica").value(nullValue()));

        sellar(idDte);
        String dui = String.format("9%07d-1", Integer.parseInt(sufijo));
        jdbc.sql("update tb_empleados set id_usuario = :u, dui = :d where id_empleado = :e")
                .param("u", idUsuario).param("d", dui).param("e", karla).update();
        detalle(idDte)
                .andExpect(jsonPath("$.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.selloRecibido").value(sello(idDte)))
                .andExpect(jsonPath("$.anulacion.hasta").value(Fechas.hoy().plusMonths(3).toString()))
                .andExpect(jsonPath("$.anulacion.bloqueo").value(nullValue()))
                .andExpect(jsonPath("$.responsable.nombre").value("Karla " + sufijo + " POS"))
                .andExpect(jsonPath("$.responsable.tipoDocumento").value("13"))
                .andExpect(jsonPath("$.responsable.numDocumento").value(dui))
                .andExpect(jsonPath("$.json.firmaElectronica").value("firma.de.prueba"))
                .andExpect(jsonPath("$.json.selloRecibido").value(sello(idDte)));

        jdbc.sql("""
                insert into tb_dtes_invalidaciones (id_dte, codigo_generacion, fec_emi, hor_emi, tipo_anulacion, motivo_anulacion,
                                                    nombre_responsable, tip_doc_responsable, num_doc_responsable,
                                                    nombre_solicita, tip_doc_solicita, num_doc_solicita, id_usuario)
                values (:d, gen_random_uuid(), current_date, localtime, 2, 'La clienta no se llevó el producto',
                        'Karla', '13', :dui, 'Cliente', '13', '00000000-0', :u)
                """).param("d", idDte).param("dui", dui).param("u", idUsuario).update();
        detalle(idDte)
                .andExpect(jsonPath("$.anulacion.bloqueo").value("ANULADO"))
                .andExpect(jsonPath("$.invalidacion.tipoAnulacion").value(2))
                .andExpect(jsonPath("$.invalidacion.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.invalidacion.motivo").value("La clienta no se llevó el producto"))
                .andExpect(jsonPath("$.invalidacion.reemplazo").value(nullValue()));

        mvc.perform(get("/api/dtes/0").with(authentication(sesion)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No se encontró el documento."));
    }

    @Test
    void elCreditoFiscalYSuNotaDeCredito() throws Exception {
        int idCcf = cobrarYDarElDte(venta("03", conNit, null, "0", null,
                servicio(corte, "35.00", karla) + ", " + producto(idProducto, 2, "12.50", karla), pago(efectivo, "59.99", null, null)));
        sellar(idCcf);
        LocalDate hoy = Fechas.hoy();
        detalle(idCcf)
                .andExpect(jsonPath("$.lineas[0].venta").value(30.97))
                .andExpect(jsonPath("$.lineas[1].venta").value(22.12))
                .andExpect(jsonPath("$.anulacion.hasta").value(DiasHabiles.decimoHabilDelMesSiguiente(hoy).toString()))
                .andExpect(jsonPath("$.anulacion.bloqueo").value(nullValue()))
                .andExpect(jsonPath("$.notaCredito.hasta").value(hoy.plusMonths(3).toString()))
                .andExpect(jsonPath("$.notaCredito.bloqueo").value(nullValue()))
                .andExpect(jsonPath("$.ubicacion.receptor").value(containsString(", ")))
                .andExpect(jsonPath("$.idCliente").value(conNit));

        List<Integer> lineas = jdbc.sql("select id_detalle_venta from tb_detalle_ventas d join tb_dtes t on t.id_venta = d.id_venta "
                        + "where t.id_dte = :d order by id_detalle_venta").param("d", idCcf).query(Integer.class).list();
        int idNc = insertar("""
                insert into tb_dtes (id_emisor, id_cliente, id_usuario, id_dte_relacionado, tipo_dte, version, ambiente, codigo_generacion,
                                     numero_control, fec_emi, hor_emi, receptor_tipo_documento, receptor_num_documento, receptor_nrc,
                                     receptor_nombre, total_gravada, total_iva, total_pagar, json_dte, estado, sello_recibido,
                                     fh_procesamiento, tipo_ingreso_renta)
                select id_emisor, id_cliente, id_usuario, id_dte, '05', 3, ambiente, gen_random_uuid(),
                       'DTE-05-M001P001-' || lpad(:n, 15, '0'), fec_emi, hor_emi, receptor_tipo_documento, receptor_num_documento,
                       receptor_nrc, receptor_nombre, 22.12, 2.88, 25.00,
                       jsonb_build_object('emisor', json_dte->'emisor', 'receptor', json_dte->'receptor',
                                          'cuerpoDocumento', jsonb_build_array(jsonb_build_object(
                                              'numItem', 1, 'tipoItem', 1, 'descripcion', 'Shampoo devuelto', 'cantidad', 2,
                                              'precioUni', 11.06, 'montoDescu', 0, 'ventaGravada', 22.12))),
                       'PROCESADO', 'SELLONC', now(), tipo_ingreso_renta
                  from tb_dtes where id_dte = :d
                returning id_dte
                """, "n", "9" + sufijo, "d", idCcf);
        jdbc.sql("insert into tb_nc_detalle (id_dte, id_detalle_venta, cantidad, monto_sin_iva) values (:nc, :l, 2, 22.12)")
                .param("nc", idNc).param("l", lineas.get(1)).update();
        detalle(idCcf)
                .andExpect(jsonPath("$.anulacion.bloqueo").value("TIENE_NC"))
                .andExpect(jsonPath("$.lineas[0].acreditada").value(0))
                .andExpect(jsonPath("$.lineas[1].acreditada").value(2))
                .andExpect(jsonPath("$.notaCredito.bloqueo").value(nullValue()))
                .andExpect(jsonPath("$.notasCredito.length()").value(1))
                .andExpect(jsonPath("$.notasCredito[0].idDte").value(idNc))
                .andExpect(jsonPath("$.notasCredito[0].totalPagar").value(25.00));

        detalle(idNc)
                .andExpect(jsonPath("$.tipoDte").value("05"))
                .andExpect(jsonPath("$.anulacion.bloqueo").value("NOTA_CREDITO"))
                .andExpect(jsonPath("$.notaCredito").value(nullValue()))
                .andExpect(jsonPath("$.pagos.length()").value(0))
                .andExpect(jsonPath("$.relacionado.idDte").value(idCcf))
                .andExpect(jsonPath("$.relacionado.tipoDte").value("03"))
                .andExpect(jsonPath("$.lineas.length()").value(1))
                .andExpect(jsonPath("$.lineas[0].idDetalleVenta").value(lineas.get(1)))
                .andExpect(jsonPath("$.lineas[0].tipo").value("PRODUCTO"))
                .andExpect(jsonPath("$.lineas[0].descripcion").value("Shampoo devuelto"));

        jdbc.sql("insert into tb_nc_detalle (id_dte, id_detalle_venta, cantidad, monto_sin_iva) values (:nc, :l, 1, 30.97)")
                .param("nc", idNc).param("l", lineas.get(0)).update();
        detalle(idCcf).andExpect(jsonPath("$.notaCredito.bloqueo").value("TODO_ACREDITADO"));

        jdbc.sql("update tb_dtes set estado = 'INVALIDADO' where id_dte = :nc").param("nc", idNc).update();
        detalle(idCcf)
                .andExpect(jsonPath("$.anulacion.bloqueo").value(nullValue()))
                .andExpect(jsonPath("$.lineas[1].acreditada").value(0))
                .andExpect(jsonPath("$.notaCredito.bloqueo").value(nullValue()));
    }

    @Test
    void unRechazoTraeLoQueDijoHacienda() throws Exception {
        int idDte = cobrarYDarElDte(venta("01", sinNit, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)));
        jdbc.sql("update tb_dtes set estado = 'RECHAZADO' where id_dte = :d").param("d", idDte).update();
        jdbc.sql("""
                insert into tb_dtes_transmisiones (id_dte, intento, servicio, http_status, estado, descripcion_msg, observaciones, fh_procesamiento)
                values (:d, 1, 'RECEPCION', 200, 'RECHAZADO', 'RECEPTOR INVALIDO', '["Revise el correo de la clienta"]', now())
                """).param("d", idDte).update();
        detalle(idDte)
                .andExpect(jsonPath("$.estado").value("RECHAZADO"))
                .andExpect(jsonPath("$.anulacion.bloqueo").value("SIN_SELLO"))
                .andExpect(jsonPath("$.rechazo.descripcionMsg").value("RECEPTOR INVALIDO"))
                .andExpect(jsonPath("$.rechazo.observaciones[0]").value("Revise el correo de la clienta"))
                .andExpect(jsonPath("$.rechazo.corregirHasta").value(notNullValue()))
                .andExpect(jsonPath("$.json.receptor.nombre").value(startsWith("Carmen")));
    }

    @Test
    void laNotaDeCreditoDeUnCreditoFiscal() throws Exception {
        int idCcf = cobrarYDarElDte(venta("03", conNit, null, "0", null,
                servicio(corte, "35.00", karla) + ", " + producto(idProducto, 2, "12.50", karla), pago(efectivo, "59.99", null, null)));
        sellar(idCcf);
        List<Integer> lineas = lineasDe(idCcf);
        String codigoCcf = jdbc.sql("select upper(codigo_generacion::text) from tb_dtes where id_dte = :d").param("d", idCcf)
                .query(String.class).single();
        assertEquals(3, contar("select cantidad_disponible::bigint from tb_lotes where id_lote = :l", "l", idLote));

        String respuesta = notaCredito(idCcf, contador, nc("Una botella llegó dañada.", lineaNc(lineas.get(1), 1), efectivo, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoDte").value("05"))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.numeroControl").value(startsWith("DTE-05-")))
                .andExpect(jsonPath("$.idVenta").value(nullValue()))
                .andExpect(jsonPath("$.idDteRelacionado").value(idCcf))
                .andExpect(jsonPath("$.relacionado.idDte").value(idCcf))
                .andExpect(jsonPath("$.idCliente").value(conNit))
                .andExpect(jsonPath("$.totalGravada").value(11.06))
                .andExpect(jsonPath("$.totalIva").value(1.44))
                .andExpect(jsonPath("$.totalPagar").value(12.50))
                .andExpect(jsonPath("$.pagos.length()").value(0))
                .andExpect(jsonPath("$.lineas.length()").value(1))
                .andExpect(jsonPath("$.lineas[0].idDetalleVenta").value(lineas.get(1)))
                .andExpect(jsonPath("$.lineas[0].cantidad").value(1))
                .andExpect(jsonPath("$.lineas[0].venta").value(11.06))
                .andExpect(jsonPath("$.anulacion.bloqueo").value("NOTA_CREDITO"))
                .andExpect(jsonPath("$.json.identificacion.version").value(4))
                .andExpect(jsonPath("$.json.identificacion.fusion").value(nullValue()))
                .andExpect(jsonPath("$.json.documentoRelacionado[0].tipoDocumento").value("03"))
                .andExpect(jsonPath("$.json.documentoRelacionado[0].tipoGeneracion").value(2))
                .andExpect(jsonPath("$.json.documentoRelacionado[0].numeroDocumento").value(codigoCcf))
                .andExpect(jsonPath("$.json.cuerpoDocumento[0].numeroDocumento").value(codigoCcf))
                .andExpect(jsonPath("$.json.cuerpoDocumento[0].totalIva").value(0))
                .andExpect(jsonPath("$.json.resumen.totalIva").value(0))
                .andExpect(jsonPath("$.json.resumen.tributos[0].codigo").value("20"))
                .andExpect(jsonPath("$.json.resumen.tributos[0].valor").value(1.44))
                .andExpect(jsonPath("$.json.resumen.montoTotalOperacion").value(12.50))
                .andExpect(jsonPath("$.json.receptor.tipoDocumento").value("36"))
                .andExpect(jsonPath("$.json.receptor.numDocumento").value("06141234567890"))
                .andExpect(jsonPath("$.json.emisor.codEstable").doesNotExist())
                .andExpect(jsonPath("$.json.resumen.observaciones").value("Una botella llegó dañada."))
                .andExpect(jsonPath("$.json.resumen.totalLetras").value("DOCE 50/100 USD"))
                .andReturn().getResponse().getContentAsString();
        int idNc = JsonPath.read(respuesta, "$.idDte");
        String jsonNc = jdbc.sql("select json_dte::text from tb_dtes where id_dte = :d").param("d", idNc).query(String.class).single();
        assertEquals("", EsquemasDte.errores(jsonNc), jsonNc);

        assertEquals(4, contar("select cantidad_disponible::bigint from tb_lotes where id_lote = :l", "l", idLote));
        assertEquals(1, contar("""
                select count(*) from tb_movimientos_inventario k join tb_nc_detalle n on n.id_nc_detalle = k.id_nc_detalle
                 where n.id_dte = :nc and k.tipo = 'DEVOLUCION_NC' and k.cantidad = 1 and k.id_lote = :l
                """, "nc", idNc, "l", idLote));
        assertEquals("-2.00", jdbc.sql("select monto::text from tb_comisiones where id_dte_origen = :nc and motivo = 'NOTA_CREDITO'")
                .param("nc", idNc).query(String.class).single());
        assertEquals("12.50", jdbc.sql("select monto::text from tb_reembolsos where id_dte_nc = :nc and id_forma_pago = :f and id_caja = :c")
                .param("nc", idNc).param("f", efectivo).param("c", idCaja).query(String.class).single());
        assertEquals(1, contar("select count(*) from tb_bitacora where modulo = 'ANULACIONES' and accion = 'NOTA_CREDITO' and entidad_id = "
                + "(select numero_control from tb_dtes where id_dte = :nc)", "nc", idNc));
        mvc.perform(get("/api/cajas/actual").with(authentication(sesion)))
                .andExpect(jsonPath("$.caja.efectivoEsperado").value(97.49));

        detalle(idCcf)
                .andExpect(jsonPath("$.lineas[1].acreditada").value(1))
                .andExpect(jsonPath("$.notasCredito.length()").value(1))
                .andExpect(jsonPath("$.anulacion.bloqueo").value(nullValue()));

        int idNc2 = JsonPath.read(notaCredito(idCcf, administradora, nc("La clienta canceló el resto.",
                        lineaNc(lineas.get(0), 1) + ", " + lineaNc(lineas.get(1), 1), efectivo, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalGravada").value(42.03))
                .andExpect(jsonPath("$.totalIva").value(5.46))
                .andExpect(jsonPath("$.totalPagar").value(47.49))
                .andReturn().getResponse().getContentAsString(), "$.idDte");
        jsonNc = jdbc.sql("select json_dte::text from tb_dtes where id_dte = :d").param("d", idNc2).query(String.class).single();
        assertEquals("", EsquemasDte.errores(jsonNc), jsonNc);
        assertEquals("0.00", jdbc.sql("""
                        select sum(monto)::text from tb_comisiones c join tb_detalle_ventas d on d.id_detalle_venta = c.id_detalle_venta
                         join tb_dtes t on t.id_venta = d.id_venta where t.id_dte = :ccf
                        """).param("ccf", idCcf).query(String.class).single());
        detalle(idCcf).andExpect(jsonPath("$.notaCredito.bloqueo").value("TODO_ACREDITADO"));
        notaCredito(idCcf, administradora, nc("Otra vez la botella.", lineaNc(lineas.get(1), 1), efectivo, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.linea-0").value("Shampoo POS " + sufijo + " ya se acreditó completo."));
    }

    @Test
    void lasReglasDeLaNotaDeCredito() throws Exception {
        int idFactura = cobrarYDarElDte(venta("01", null, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)));
        sellar(idFactura);
        int idCcf = cobrarYDarElDte(venta("03", conNit, null, "0", null,
                servicio(corte, "35.00", karla) + ", " + producto(idProducto, 2, "12.50", karla), pago(efectivo, "59.99", null, null)));
        List<Integer> lineas = lineasDe(idCcf);
        String valida = nc("Una botella llegó dañada.", lineaNc(lineas.get(1), 1), efectivo, null);

        notaCredito(idCcf, sesion, valida).andExpect(status().isForbidden());
        notaCredito(idCcf, auditor, valida).andExpect(status().isForbidden());
        notaCredito(0, administradora, valida).andExpect(status().isNotFound());
        notaCredito(idFactura, administradora, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"))
                .andExpect(jsonPath("$.mensaje").value(startsWith("La nota de crédito solo corrige un crédito fiscal")));
        notaCredito(idCcf, administradora, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("El crédito fiscal todavía no tiene el sello de Hacienda."));

        sellar(idCcf);
        notaCredito(idCcf, administradora, "{ }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.motivo").value("Escriba el motivo, de 5 a 3000 caracteres."))
                .andExpect(jsonPath("$.campos.lineas").value("Elija al menos una línea."))
                .andExpect(jsonPath("$.campos.reembolso").value("Elija cómo se devuelve el dinero."));
        notaCredito(idCcf, administradora, nc("Malo", lineaNc(0, 1) + ", " + lineaNc(lineas.get(1), 3) + ", " + lineaNc(lineas.get(1), 1),
                        tarjeta, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.motivo").exists())
                .andExpect(jsonPath("$.campos.linea-0").value("Esa línea no es de este crédito fiscal."))
                .andExpect(jsonPath("$.campos.linea-1").value("La cantidad de Shampoo POS " + sufijo + " va de 1 a 2."))
                .andExpect(jsonPath("$.campos.linea-2").value("Shampoo POS " + sufijo + " ya está en otra línea."))
                .andExpect(jsonPath("$.campos.reembolso").value("Elija una de las formas con que se pagó la venta."));

        jdbc.sql("update tb_cajas set estado = 'CERRADA', cerrada_en = now() where id_caja = :c").param("c", idCaja).update();
        notaCredito(idCcf, contador, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAJA_CERRADA"));

        jdbc.sql("update tb_dtes set fec_emi = fec_emi - interval '4 months' where id_dte = :d").param("d", idCcf).update();
        notaCredito(idCcf, administradora, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("FUERA_DE_PLAZO"));
        assertEquals(0, contar("select count(*) from tb_dtes where id_dte_relacionado = :d", "d", idCcf));
    }

    @Test
    void anularUnaFacturaPorqueSeDeshizoLaVenta() throws Exception {
        int idDte = cobrarYDarElDte(venta("01", null, null, "0", null,
                servicio(corte, "35.00", karla) + ", " + producto(idProducto, 2, "12.50", karla),
                pago(efectivo, "30.00", null, null) + ", " + pago(tarjeta, "30.00", "4512", null)));
        sellar(idDte);
        prepararAnulacion();
        when(hacienda.anular(anyString(), anyString())).thenReturn(Optional.of(procesado("SELLODELEVENTO")));
        assertEquals(3, contar("select cantidad_disponible::bigint from tb_lotes where id_lote = :l", "l", idLote));

        invalidar(idDte, sesion, invalidacion(2, "Cobro duplicado: la tarjeta se pasó dos veces.", null,
                reembolso(efectivo, "30.00", null) + ", " + reembolso(tarjeta, "30.00", "Anulación voucher 4512")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("INVALIDADO"))
                .andExpect(jsonPath("$.anulacion.bloqueo").value("ANULADO"))
                .andExpect(jsonPath("$.invalidacion.tipoAnulacion").value(2))
                .andExpect(jsonPath("$.invalidacion.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.invalidacion.motivo").value("Cobro duplicado: la tarjeta se pasó dos veces."))
                .andExpect(jsonPath("$.invalidacion.solicitante").value("Carmen Aguilar"))
                .andExpect(jsonPath("$.invalidacion.responsable").value("Karla " + sufijo + " POS"))
                .andExpect(jsonPath("$.invalidacion.reemplazo").value(nullValue()));

        assertEquals(1, contar("""
                select count(*) from tb_ventas v join tb_dtes d on d.id_venta = v.id_venta
                 where d.id_dte = :d and v.estado = 'ANULADA' and v.motivo_anulacion like 'Cobro duplicado%'
                """, "d", idDte));
        assertEquals(5, contar("select cantidad_disponible::bigint from tb_lotes where id_lote = :l", "l", idLote));
        assertEquals("0.00", jdbc.sql("""
                        select sum(c.monto)::text from tb_comisiones c join tb_detalle_ventas dv on dv.id_detalle_venta = c.id_detalle_venta
                          join tb_dtes d on d.id_venta = dv.id_venta where d.id_dte = :d
                        """).param("d", idDte).query(String.class).single());
        assertEquals("60.00", jdbc.sql("""
                        select sum(r.monto)::text from tb_reembolsos r join tb_dtes d on d.id_venta = r.id_venta
                         where d.id_dte = :d and r.id_invalidacion is not null and r.id_caja = :c
                        """).param("d", idDte).param("c", idCaja).query(String.class).single());
        mvc.perform(get("/api/cajas/actual").with(authentication(sesion)))
                .andExpect(jsonPath("$.caja.efectivoEsperado").value(50.00));
        String evento = eventoMasReciente(idDte);
        assertEquals("", EsquemasDte.erroresDeInvalidacion(evento), evento);
        String codigoR = JsonPath.read(evento, "$.documento.codigoGeneracionR");
        String selloEnEvento = JsonPath.read(evento, "$.documento.selloRecibido");
        assertEquals(null, codigoR);
        assertEquals(sello(idDte), selloEnEvento);
        assertEquals(1, contar("select count(*) from tb_dtes_transmisiones t join tb_dtes_invalidaciones i on "
                + "i.id_dte_invalidacion = t.id_dte_invalidacion where i.id_dte = :d and t.servicio = 'INVALIDACION' and t.estado = 'PROCESADO'",
                "d", idDte));
        assertEquals(1, contar("select count(*) from tb_bitacora where modulo = 'ANULACIONES' and accion = 'ANULAR' and entidad_id = "
                + "(select numero_control from tb_dtes where id_dte = :d)", "d", idDte));
        verify(hacienda, never()).recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString());
    }

    @Test
    void corregirLaClientaDeUnCreditoFiscal() throws Exception {
        int otra = insertar("""
                insert into tb_clientes (nombre, apellido, telefono, nit, nrc, razon_social, cod_actividad, id_distrito, complemento)
                values ('Otra', :a, '2222-0002', '06149999999999', '999999', 'Otra Empresa, S.A.', '96020',
                        (select min(id_distrito) from tb_cat_distritos), 'Calle de prueba 2') returning id_cliente
                """, "a", "POS " + sufijo);
        int idCcf = cobrarYDarElDte(venta("03", conNit, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)));
        sellar(idCcf);
        prepararAnulacion();
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(procesado("SELLODELREEMPLAZO")));
        when(hacienda.anular(anyString(), anyString()))
                .thenReturn(Optional.of(rechazado("DOCUMENTO NO VALIDO", "Revise el sello")), Optional.of(procesado("SELLODELEVENTO")));
        String cuerpo = invalidacion(1, "La razón social era de otra empresa.", otra, "");

        invalidar(idCcf, sesion, cuerpo)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("RECHAZADO_MH"))
                .andExpect(jsonPath("$.mensaje").value(startsWith("Hacienda rechazó la anulación: DOCUMENTO NO VALIDO")))
                .andExpect(jsonPath("$.observaciones[0]").value("Revise el sello"));
        detalle(idCcf)
                .andExpect(jsonPath("$.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.anulacion.bloqueo").value(nullValue()))
                .andExpect(jsonPath("$.invalidacion.estado").value("RECHAZADO"))
                .andExpect(jsonPath("$.invalidacion.reemplazo.idDte").value(notNullValue()));

        String respuesta = invalidar(idCcf, sesion, cuerpo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("INVALIDADO"))
                .andExpect(jsonPath("$.invalidacion.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.invalidacion.tipoAnulacion").value(1))
                .andExpect(jsonPath("$.invalidacion.reemplazo.numeroControl").value(startsWith("DTE-03-")))
                .andReturn().getResponse().getContentAsString();
        verify(hacienda, times(1)).recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString());
        int idReemplazo = JsonPath.read(respuesta, "$.invalidacion.reemplazo.idDte");
        detalle(idReemplazo)
                .andExpect(jsonPath("$.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.selloRecibido").value("SELLODELREEMPLAZO"))
                .andExpect(jsonPath("$.idCliente").value(otra))
                .andExpect(jsonPath("$.reemplazaA.idDte").value(idCcf))
                .andExpect(jsonPath("$.json.receptor.nombre").value("Otra Empresa, S.A."))
                .andExpect(jsonPath("$.lineas.length()").value(1))
                .andExpect(jsonPath("$.pagos.length()").value(1));
        String jsonReemplazo = jdbc.sql("select json_dte::text from tb_dtes where id_dte = :d").param("d", idReemplazo)
                .query(String.class).single();
        assertEquals("", EsquemasDte.errores(jsonReemplazo), jsonReemplazo);
        String evento = eventoMasReciente(idCcf);
        assertEquals("", EsquemasDte.erroresDeInvalidacion(evento), evento);
        String codigoReemplazo = JsonPath.read(jsonReemplazo, "$.identificacion.codigoGeneracion");
        String codigoR = JsonPath.read(evento, "$.documento.codigoGeneracionR");
        String tipoDocumento = JsonPath.read(evento, "$.documento.tipoDocumento");
        assertEquals(codigoReemplazo, codigoR);
        assertEquals("36", tipoDocumento);
        assertEquals(1, contar("""
                select count(*) from tb_ventas v join tb_dtes d on d.id_venta = v.id_venta where d.id_dte = :d and v.estado = 'COBRADA'
                """, "d", idCcf));
        assertEquals(0, contar("select count(*) from tb_reembolsos r join tb_dtes d on d.id_venta = r.id_venta where d.id_dte = :d",
                "d", idCcf));
    }

    @Test
    void lasReglasDeLaAnulacion() throws Exception {
        int idDte = cobrarYDarElDte(venta("01", null, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)));
        String valida = invalidacion(2, "Cobro duplicado de prueba.", null, reembolso(efectivo, "35.00", null));

        invalidar(idDte, sesion, valida)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                .andExpect(jsonPath("$.mensaje").value("Su usuario no está enlazado a una empleada con DUI: no puede anular documentos."));
        prepararAnulacion();
        invalidar(idDte, administradora, valida)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        invalidar(idDte, contador, valida).andExpect(status().isForbidden());
        invalidar(0, sesion, valida).andExpect(status().isNotFound());
        invalidar(idDte, sesion, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"))
                .andExpect(jsonPath("$.mensaje").value("El documento todavía no tiene el sello de Hacienda."));

        int idCcf = cobrarYDarElDte(venta("03", conNit, null, "0", null,
                servicio(corte, "35.00", karla) + ", " + producto(idProducto, 2, "12.50", karla), pago(efectivo, "59.99", null, null)));
        sellar(idCcf);
        int idNc = JsonPath.read(notaCredito(idCcf, administradora, nc("Una botella llegó dañada.", lineaNc(lineasDe(idCcf).get(1), 1),
                efectivo, null)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.idDte");
        jdbc.sql("update tb_dtes set estado = 'PROCESADO', sello_recibido = rpad('NC', 40, '0'), fh_procesamiento = now() where id_dte = :d")
                .param("d", idNc).update();
        invalidar(idCcf, sesion, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TIENE_NC"));
        invalidar(idNc, sesion, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("La nota de crédito no se anula desde aquí, por ahora."));

        sellar(idDte);
        invalidar(idDte, sesion, "{ }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.tipoAnulacion").exists())
                .andExpect(jsonPath("$.campos.motivo").value("Escriba el motivo, de 5 a 200 caracteres."))
                .andExpect(jsonPath("$.campos.solicitante-nombre").exists())
                .andExpect(jsonPath("$.campos.solicitante-tipo").value("Elija el tipo de documento."))
                .andExpect(jsonPath("$.campos.solicitante-numero").exists());
        invalidar(idDte, sesion, valida.replace("00000001-8", "000000018"))
                .andExpect(jsonPath("$.campos.solicitante-numero").value("El DUI va así: 00000000-0."));
        invalidar(idDte, sesion, valida.replace("00000001-8", "00000001-1"))
                .andExpect(jsonPath("$.campos.solicitante-numero").value("Ese DUI no existe: revise el último dígito."));
        invalidar(idDte, sesion, invalidacion(2, "Cobro duplicado de prueba.", null, reembolso(tarjeta, "35.00", "1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.reembolso-0").value("Elija una de las formas con que se pagó la venta."))
                .andExpect(jsonPath("$.campos.reembolsos").value(startsWith("Falta devolver $35.00 con ")));
        invalidar(idDte, sesion, invalidacion(2, "Cobro duplicado de prueba.", null, reembolso(efectivo, "30.00", null)))
                .andExpect(jsonPath("$.campos.reembolso-0").value(allOf(startsWith("Con "), endsWith(" se devuelven $35.00, lo mismo que se pagó."))));
        invalidar(idDte, sesion, invalidacion(1, "Cobro duplicado de prueba.", null, ""))
                .andExpect(jsonPath("$.campos.cliente").value("Elija la clienta correcta."));

        jdbc.sql("update tb_emisores set cod_estable_mh = null where activo").update();
        invalidar(idDte, sesion, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("EMISOR_FALTANTE"));
        jdbc.sql("update tb_emisores set cod_estable_mh = '0001' where activo").update();

        when(hacienda.conectado()).thenReturn(false);
        invalidar(idDte, sesion, valida)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("HACIENDA_SIN_RESPUESTA"));
        assertEquals(0, contar("select count(*) from tb_dtes_invalidaciones where id_dte = :d", "d", idDte));
        when(hacienda.conectado()).thenReturn(true);

        jdbc.sql("update tb_cajas set estado = 'CERRADA', cerrada_en = now() where id_caja = :c").param("c", idCaja).update();
        invalidar(idDte, sesion, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CAJA_CERRADA"));

        jdbc.sql("update tb_dtes set fh_procesamiento = now() - interval '4 months' where id_dte = :d").param("d", idDte).update();
        invalidar(idDte, sesion, valida)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("FUERA_DE_PLAZO"));
        verify(hacienda, never()).anular(anyString(), anyString());
    }

    static String con(String linea, Integer idPromocion, String tipo, String valor, String motivo) {
        return linea.substring(0, linea.lastIndexOf('}')) + ", \"idPromocion\": %s, \"descuentoTipo\": %s, \"descuentoValor\": %s, \"motivoDescuento\": %s }"
                .formatted(idPromocion, tipo == null ? "null" : "\"" + tipo + "\"", valor, motivo == null ? "null" : "\"" + motivo + "\"");
    }

    int promocion(String tipo, String valor, Integer lleva, Integer paga, String alcance, String columna, int idArticulo, String dias) {
        int id = jdbc.sql("""
                        insert into tb_promociones (nombre, tipo, valor, lleva, paga, alcance)
                        values (:n, :t, cast(:v as numeric), cast(:l as smallint), cast(:p as smallint), :a) returning id_promocion
                        """)
                .param("n", "Promo " + sufijo).param("t", tipo).param("v", valor).param("l", lleva).param("p", paga).param("a", alcance)
                .query(Integer.class).single();
        jdbc.sql("insert into tb_promocion_articulos (id_promocion, alcance, " + columna + ") values (:i, :a, :x)")
                .param("i", id).param("a", alcance).param("x", idArticulo).update();
        jdbc.sql("insert into tb_promocion_fechas (id_promocion, desde, dias) values (:i, :d, :s)")
                .param("i", id).param("d", Fechas.hoy()).param("s", dias).update();
        return id;
    }

    int servicioDe25() {
        return insertar("insert into tb_servicios (nombre_servicio, id_especialidad, precio) "
                        + "select :n, id_especialidad, 25.00 from tb_servicios where id_servicio = :s returning id_servicio",
                "n", "Tratamiento POS " + sufijo, "s", corte);
    }

    void productoA5() {
        jdbc.sql("update tb_productos set precio_venta = 5.00 where id_producto = :p").param("p", idProducto).update();
    }

    Map<String, Object> primeraLinea(ResultActions cobro) throws Exception {
        int idVenta = JsonPath.read(cobro.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.idVenta");
        cumpleElEsquema(idVenta);
        return jdbc.sql("""
                        select d.*, v.descuento as descuento_venta, v.motivo_descuento as motivo_venta,
                               (t.json_dte::jsonb #>> '{cuerpoDocumento,0,montoDescu}')::numeric(12, 2) as monto_descu
                          from tb_detalle_ventas d join tb_ventas v using (id_venta) join tb_dtes t using (id_venta)
                         where d.id_venta = :v order by d.id_detalle_venta limit 1
                        """).param("v", idVenta).query().singleRow();
    }

    static void igual(String esperado, Object valor) {
        assertEquals(esperado, valor == null ? null : valor.toString());
    }

    @Test
    void laPromocionYElDescuentoAManoDeUnaLinea() throws Exception {
        int servicio = servicioDe25();
        int promo = promocion("PORCENTAJE", "20", null, null, "SERVICIO", "id_servicio", servicio, "");
        ResultActions r = cobrar(venta("01", null, null, "null", null,
                con(servicio(servicio, "25.00", karla), promo, "PORCENTAJE", "10", "Clienta frecuente"), pago(efectivo, "18.00", null, "20.00")));
        r.andExpect(jsonPath("$.descuento").value(7.0)).andExpect(jsonPath("$.total").value(18.0));
        Map<String, Object> d = primeraLinea(r);
        igual("7.00", d.get("descuento"));
        igual("5.00", d.get("descuento_promocion"));
        igual("10.00", d.get("descuento_pct"));
        igual("Clienta frecuente", d.get("motivo_descuento"));
        igual("Clienta frecuente", d.get("motivo_venta"));
        igual("7.00", d.get("descuento_venta"));
        igual("7.00", d.get("monto_descu"));
        assertEquals(promo, d.get("id_promocion"));
    }

    @Test
    void elDosPorUnoSacaLasDosUnidadesPorPeps() throws Exception {
        productoA5();
        int promo = promocion("LLEVA_PAGA", null, 2, 1, "MARCA", "id_marca",
                insertar("select id_marca from tb_productos where id_producto = :p", "p", idProducto), "");
        jdbc.sql("update tb_lotes set cantidad_inicial = 1, cantidad_disponible = 1 where id_lote = :l").param("l", idLote).update();
        int segundo = insertar("insert into tb_lotes (id_producto, costo_unitario, cantidad_inicial, fecha_ingreso) values (:p, 7.00, 10, now() + interval '1 minute') returning id_lote", "p", idProducto);
        jdbc.sql("update tb_lotes set cantidad_disponible = 10 where id_lote = :l").param("l", segundo).update();

        ResultActions r = cobrar(venta("01", null, null, "null", null, con(producto(idProducto, 2, "5.00", karla), promo, null, "null", null),
                pago(efectivo, "5.00", null, "5.00")));
        r.andExpect(jsonPath("$.descuento").value(5.0)).andExpect(jsonPath("$.total").value(5.0));
        Map<String, Object> d = primeraLinea(r);
        igual("5.00", d.get("descuento_promocion"));
        igual("13.80", d.get("costo_peps"));
        igual(null, d.get("motivo_venta"));
        assertEquals(2, d.get("cantidad"));
        igual("4.00", jdbc.sql("select monto from tb_comisiones where id_detalle_venta = :d").param("d", d.get("id_detalle_venta")).query().singleValue());

        cobrar(venta("01", null, null, "null", null, con(producto(idProducto, 3, "5.00", karla), promo, null, "null", null),
                pago(efectivo, "10.00", null, "10.00"))).andExpect(status().isCreated()).andExpect(jsonPath("$.descuento").value(5.0));
        ResultActions conManual = cobrar(venta("01", null, null, "null", null,
                con(producto(idProducto, 2, "5.00", karla), promo, "PORCENTAJE", "10", "Cumpleaños"), pago(efectivo, "4.50", null, "5.00")));
        conManual.andExpect(status().isCreated()).andExpect(jsonPath("$.descuento").value(5.5))
                .andExpect(jsonPath("$.subtotalSinIva").value(3.98)).andExpect(jsonPath("$.iva").value(0.52)).andExpect(jsonPath("$.total").value(4.5));

        //dos líneas del mismo producto cuentan juntas; con una sola unidad no hay promoción que guardar
        cobrar(venta("01", null, null, "null", null, con(producto(idProducto, 1, "5.00", karla), promo, null, "null", null) + ", "
                + con(producto(idProducto, 1, "5.00", ligia), promo, null, "null", null), pago(efectivo, "5.00", null, "5.00")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.descuento").value(5.0));
        Map<String, Object> sola = primeraLinea(cobrar(venta("01", null, null, "null", null,
                con(producto(idProducto, 1, "5.00", karla), promo, null, "null", null), pago(efectivo, "5.00", null, "5.00"))));
        igual("0.00", sola.get("descuento"));
        assertEquals(null, sola.get("id_promocion"));
    }

    @Test
    void laPromocionEnCreditoFiscalVaSinIva() throws Exception {
        int servicio = servicioDe25();
        int promo = promocion("PORCENTAJE", "20", null, null, "ESPECIALIDAD", "id_especialidad",
                insertar("select id_especialidad from tb_servicios where id_servicio = :s", "s", servicio), "");
        ResultActions r = cobrar(venta("03", conNit, null, "null", null, con(servicio(servicio, "25.00", karla), promo, null, "null", null),
                pago(efectivo, "20.00", null, "20.00")));
        r.andExpect(jsonPath("$.descuento").value(4.42)).andExpect(jsonPath("$.subtotalSinIva").value(17.7))
                .andExpect(jsonPath("$.iva").value(2.3)).andExpect(jsonPath("$.total").value(20.0));
        Map<String, Object> d = primeraLinea(r);
        igual("4.42", d.get("descuento"));
        igual("4.42", d.get("descuento_promocion"));
        igual("4.42", d.get("monto_descu"));
    }

    @Test
    void unaPromocionQueNoRigeONoCubreNoSeCobra() throws Exception {
        int servicio = servicioDe25();
        String otroDia = String.valueOf(Fechas.hoy().plusDays(1).getDayOfWeek().getValue());
        int deOtroDia = promocion("PORCENTAJE", "20", null, null, "SERVICIO", "id_servicio", servicio, otroDia);
        int deOtroServicio = promocion("PORCENTAJE", "20", null, null, "SERVICIO", "id_servicio", corte, "");
        int inactiva = promocion("PORCENTAJE", "20", null, null, "SERVICIO", "id_servicio", servicio, "");
        jdbc.sql("update tb_promociones set activo = false where id_promocion = :i").param("i", inactiva).update();
        int vencida = promocion("PORCENTAJE", "20", null, null, "SERVICIO", "id_servicio", servicio, "");
        jdbc.sql("update tb_promocion_fechas set desde = :d, hasta = :h where id_promocion = :i")
                .param("d", Fechas.hoy().minusDays(9)).param("h", Fechas.hoy().minusDays(1)).param("i", vencida).update();
        for (int promo : List.of(deOtroDia, deOtroServicio, inactiva, vencida, 99999999)) {
            cobrarSinDejarRastro(venta("01", null, null, "null", null, con(servicio(servicio, "25.00", karla), promo, null, "null", null),
                    pago(efectivo, "20.00", null, "20.00")))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PROMOCION_NO_VIGENTE"));
        }
    }

    @Test
    void lasReglasDelDescuentoAMano() throws Exception {
        String[][] malos = {{"MONTO", "35.00", "Regalo"}, {"MONTO", "0", "Nada"}, {"MONTO", "1.555", "Decimales"}, {"MONTO", "null", "Sin valor"},
                {"PORCENTAJE", "100", "Todo"}, {"PORCENTAJE", "10", null}, {"MONTO", "5.00", "  "}, {"OTRO", "5.00", "Tipo"}, {null, "5.00", "Sin tipo"},
                {"MONTO", "5.00", "M".repeat(101)}};
        for (String[] m : malos) {
            cobrarSinDejarRastro(venta("01", null, null, "null", null, servicio(corte, "35.00", karla) + ", "
                    + con(servicio(corte, "35.00", karla), null, m[0], m[1], m[2]), pago(efectivo, "70.00", null, "70.00")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.campos['descuento-1']").exists())
                    .andExpect(jsonPath("$.campos['descuento-0']").doesNotExist());
        }
        cobrarSinDejarRastro(venta("01", null, null, "5.00", "Doble", con(servicio(corte, "35.00", karla), null, "MONTO", "5.00", "Doble"),
                pago(efectivo, "25.00", null, "25.00"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.descuento").exists());

        ResultActions r = cobrar(venta("01", null, null, "null", null, con(servicio(corte, "35.00", karla), null, "MONTO", "5.00", "Amiga") + ", "
                + con(servicio(keratina, "80.00", karla), null, "PORCENTAJE", "50", "Reclamo") + ", "
                + con(servicio(corte, "35.00", karla), null, "MONTO", "1.00", "Amiga"), pago(efectivo, "104.00", null, "104.00")));
        Map<String, Object> d = primeraLinea(r);
        igual("5.00", d.get("descuento"));
        igual("0.00", d.get("descuento_promocion"));
        igual(null, d.get("descuento_pct"));
        igual("Amiga · Reclamo", d.get("motivo_venta"));
        igual("46.00", d.get("descuento_venta"));
    }

    @Test
    @WithMockUser(roles = "CONTADOR")
    void elContadorNoCobra() throws Exception {
        mvc.perform(post("/api/ventas").contentType(MediaType.APPLICATION_JSON).content("{ }")).andExpect(status().isForbidden());
    }

    @Test
    void elBancoDelVoucherQuedaEnElPagoYElEfectivoVaSinBanco() throws Exception {
        String r = cobrar(venta("01", null, null, "0", null, servicio(corte, "35.00", karla),
                pago(tarjeta, "20.00", "A1B2C3", null, "1101030102") + ", " + pago(efectivo, "15.00", null, "20.00", BANCO)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int idVenta = JsonPath.read(r, "$.idVenta");
        assertEquals(List.of("1101030102", "-"), jdbc.sql("""
                        select coalesce(codigo_cuenta_banco, '-') from tb_pagos where id_venta = :v order by id_pago
                        """).param("v", idVenta).query(String.class).list());

        mvc.perform(get("/api/cuentas-banco").with(authentication(sesion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigoCuenta").value(BANCO))
                .andExpect(jsonPath("$[*].codigoCuenta").value(hasItem("1101030102")))
                .andExpect(jsonPath("$[*].numero", everyItem(matchesPattern("^••••[0-9]{4}$"))))
                .andExpect(jsonPath("$[*].nombre", everyItem(not(containsString("Cta")))));
    }

    String ventaSencilla() {
        return venta("01", null, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null));
    }

    Map<String, Object> estadoDte(int idDte) {
        em.clear();
        return jdbc.sql("""
                        select d.estado, d.sello_recibido, d.dte_firmado,
                               (select count(*) from tb_dtes_transmisiones t where t.id_dte = d.id_dte) as intentos,
                               (select string_agg(t.servicio || ':' || coalesce(t.http_status::text, '-') || ':' || coalesce(t.estado, '-')
                                                  || ':' || coalesce(t.error, '-'), ',' order by t.intento)
                                  from tb_dtes_transmisiones t where t.id_dte = d.id_dte) as historial,
                               (select count(*) from tb_bitacora b where b.modulo = 'HACIENDA' and b.entidad = 'DTE'
                                   and b.entidad_id = d.numero_control and b.id_usuario is null) as bitacora_sistema
                          from tb_dtes d where d.id_dte = :d
                        """).param("d", idDte).query().singleRow();
    }

    @Test
    void laVentaSeTransmiteAlCobrar() throws Exception {
        when(hacienda.conectado()).thenReturn(true);
        String sello = "2026TRANSMITIDA" + "0".repeat(25);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(new RespuestaHacienda(200, "PROCESADO", sello, OffsetDateTime.now(), "10", "001", "RECIBIDO",
                        List.of(), "firma.jws.prueba")));
        String r = cobrar(ventaSencilla())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dte.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.dte.selloRecibido").value(sello))
                .andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");
        Map<String, Object> d = estadoDte(idDte);
        assertEquals("PROCESADO", d.get("estado"));
        assertEquals(sello, String.valueOf(d.get("sello_recibido")).trim());
        assertEquals("firma.jws.prueba", d.get("dte_firmado"));
        assertEquals("RECEPCION:200:PROCESADO:-", d.get("historial"));
        assertEquals(1L, ((Number) d.get("bitacora_sistema")).longValue());
    }

    @Test
    void siHaciendaRechazaLaVentaQuedaCobradaYElDteRechazado() throws Exception {
        when(hacienda.conectado()).thenReturn(true);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(rechazado("RECEPTOR NO VÁLIDO", "Campo receptor.nombre")));
        String r = cobrar(ventaSencilla())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dte.estado").value("RECHAZADO"))
                .andExpect(jsonPath("$.dte.selloRecibido").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        int idVenta = JsonPath.read(r, "$.idVenta");
        int idDte = JsonPath.read(r, "$.dte.idDte");
        assertEquals("RECHAZADO", estadoDte(idDte).get("estado"));
        assertEquals(1L, contar("select count(*) from tb_ventas where id_venta = :v and estado = 'COBRADA'", "v", idVenta));
    }

    @Test
    void sinRespuestaPasaAContingenciaYDespuesVanElEventoYElLote() throws Exception {
        jdbc.sql("update tb_contingencias set f_fin = f_inicio, h_fin = h_inicio where f_fin is null").update();
        when(hacienda.conectado()).thenReturn(true);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString())).thenReturn(Optional.empty());
        String r = cobrar(ventaSencilla())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dte.estado").value("CONTINGENCIA"))
                .andExpect(jsonPath("$.dte.selloRecibido").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");
        String codigo = JsonPath.read(r, "$.dte.codigoGeneracion");
        String numeroControl = JsonPath.read(r, "$.dte.numeroControl");
        assertEquals("CONTINGENCIA", estadoDte(idDte).get("estado"));
        assertEquals("RECEPCION:-:-:Hacienda no respondió", estadoDte(idDte).get("historial"));
        String jsonDte = jdbc.sql("select json_dte::text from tb_dtes where id_dte = :d").param("d", idDte).query(String.class).single();
        assertEquals("", EsquemasDte.errores(jsonDte));
        assertEquals(2, (int) JsonPath.read(jsonDte, "$.identificacion.tipoModelo"));
        assertEquals(2, (int) JsonPath.read(jsonDte, "$.identificacion.tipoOperacion"));
        assertEquals(1, (int) JsonPath.read(jsonDte, "$.identificacion.tipoContingencia"));
        Map<String, Object> c = jdbc.sql("""
                        select c.id_contingencia, c.f_fin, c.estado, c.nombre_responsable, c.num_doc_responsable
                          from tb_contingencias c join tb_dtes d on d.id_contingencia = c.id_contingencia where d.id_dte = :d
                        """).param("d", idDte).query().singleRow();
        assertEquals(null, c.get("f_fin"));
        assertEquals("PENDIENTE", c.get("estado"));
        assertEquals(1L, contar("select count(*) from tb_bitacora where modulo = 'HACIENDA' and accion = 'CONTINGENCIA' and entidad_id = :n",
                "n", numeroControl));
        jdbc.sql("update tb_contingencias set f_inicio = f_inicio + 1 where id_contingencia = :c").param("c", c.get("id_contingencia")).update();
        contingencias.pasarAContingencia(idDte, numeroControl, jsonDte);
        assertEquals(1L, contar("""
                select count(*) from tb_contingencias c join tb_dtes d on d.id_contingencia = c.id_contingencia
                 where d.id_dte = :d and c.f_inicio = d.fec_emi and c.h_inicio = d.hor_emi
                """, "d", idDte));

        String r2 = cobrar(ventaSencilla())
                .andExpect(jsonPath("$.dte.estado").value("CONTINGENCIA"))
                .andReturn().getResponse().getContentAsString();
        int idDte2 = JsonPath.read(r2, "$.dte.idDte");
        String codigo2 = JsonPath.read(r2, "$.dte.codigoGeneracion");
        verify(hacienda, times(1)).recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString());
        assertEquals(1L, contar("select count(distinct id_contingencia) from tb_dtes where id_dte in (:a, :b)", "a", idDte, "b", idDte2));

        when(hacienda.enLinea(anyString())).thenReturn(true);
        when(firmador.firmar(anyString())).thenAnswer(i -> "firmado." + Integer.toHexString(i.getArgument(0, String.class).hashCode()));
        ArgumentCaptor<String> evento = ArgumentCaptor.forClass(String.class);
        when(hacienda.contingencia(anyString(), evento.capture())).thenReturn(Optional.of(new HaciendaClient.RespuestaEvento(
                200, "RECIBIDO", "2026EVENTO" + "0".repeat(30), OffsetDateTime.now(), "EVENTO RECIBIDO", List.of(), "evento.firmado")));
        String codigoLote = UUID.randomUUID().toString().toUpperCase();
        when(hacienda.lote(anyString(), anyInt(), anyString(), anyList())).thenReturn(Optional.of(
                new HaciendaClient.RespuestaLote(200, "RECIBIDO", "ENVIO", codigoLote, "001", "LOTE RECIBIDO")));
        contingencias.procesar(true);

        String jsonEvento = evento.getAllValues().stream().filter(e -> e.contains(codigo)).findFirst().orElseThrow();
        assertEquals("", EsquemasDte.erroresDeContingencia(jsonEvento));
        List<String> codigos = JsonPath.read(jsonEvento, "$.detalleDTE[*].codigoGeneracion");
        assertEquals(List.of(codigo, codigo2), codigos);
        Map<String, Object> c2 = jdbc.sql("select estado, f_fin from tb_contingencias where id_contingencia = :c")
                .param("c", c.get("id_contingencia")).query().singleRow();
        assertEquals("RECIBIDO", c2.get("estado"));
        assertEquals(true, c2.get("f_fin") != null);
        assertEquals("RECEPCION:-:-:Hacienda no respondió,LOTE:200:RECIBIDO:-", estadoDte(idDte).get("historial"));
        assertEquals("CONTINGENCIA", estadoDte(idDte).get("estado"));

        String sello = "2026LOTE" + "0".repeat(32);
        when(hacienda.consultarLote(anyString(), eq(codigoLote))).thenReturn(Optional.of(Map.of(
                codigo, procesado(sello), codigo2, rechazado("NO VÁLIDO", "Campo de prueba"))));
        contingencias.procesar(false);
        Map<String, Object> d = estadoDte(idDte);
        assertEquals("PROCESADO", d.get("estado"));
        assertEquals(sello, String.valueOf(d.get("sello_recibido")).trim());
        assertEquals(true, String.valueOf(d.get("dte_firmado")).startsWith("firmado."));
        assertEquals("RECEPCION:-:-:Hacienda no respondió,LOTE:200:RECIBIDO:-,CONSULTA:200:PROCESADO:-", d.get("historial"));
        assertEquals("RECHAZADO", estadoDte(idDte2).get("estado"));

        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(procesado("2026REENVIODELOTE" + "0".repeat(23))));
        reenviar(idDte2, sesion, "{\"receptor\": null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROCESADO"));
        ArgumentCaptor<String> reenviado = ArgumentCaptor.forClass(String.class);
        verify(hacienda, atLeastOnce()).recibirDte(anyString(), anyString(), anyInt(), eq(codigo2), reenviado.capture());
        String jsonReenviado = reenviado.getValue();
        assertEquals("", EsquemasDte.errores(jsonReenviado));
        assertEquals(1, (int) JsonPath.read(jsonReenviado, "$.identificacion.tipoModelo"));
        assertEquals(1, (int) JsonPath.read(jsonReenviado, "$.identificacion.tipoOperacion"));
        assertEquals(null, (Object) JsonPath.read(jsonReenviado, "$.identificacion.tipoContingencia"));
        assertEquals(1L, contar("select count(*) from tb_dtes where id_dte = :d and tipo_modelo = 1 and tipo_operacion = 1 and tipo_contingencia is null",
                "d", idDte2));
    }

    @Test
    void siHaciendaYaTeniaElDocumentoNoVaEnElEvento() throws Exception {
        jdbc.sql("update tb_contingencias set f_fin = f_inicio, h_fin = h_inicio where f_fin is null").update();
        when(hacienda.conectado()).thenReturn(true);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString())).thenReturn(Optional.empty());
        String r = cobrar(ventaSencilla()).andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");
        String sello = "2026YALLEGABA" + "0".repeat(27);
        when(hacienda.enLinea(anyString())).thenReturn(true);
        when(hacienda.consultar(anyString(), eq("01"), eq(JsonPath.read(r, "$.dte.codigoGeneracion")))).thenReturn(Optional.of(procesado(sello)));
        when(firmador.firmar(anyString())).thenReturn("firma.normal");
        contingencias.procesar(false);
        Map<String, Object> d = estadoDte(idDte);
        assertEquals("PROCESADO", d.get("estado"));
        assertEquals("firma.normal", d.get("dte_firmado"));
        String jsonDte = jdbc.sql("select json_dte::text from tb_dtes where id_dte = :d").param("d", idDte).query(String.class).single();
        assertEquals(1, (int) JsonPath.read(jsonDte, "$.identificacion.tipoModelo"));
        assertEquals(null, (Object) JsonPath.read(jsonDte, "$.identificacion.tipoContingencia"));
        verify(hacienda, never()).contingencia(anyString(), anyString());
    }

    @Test
    void elReintentoManualDevuelveElEstadoDeHacienda() throws Exception {
        when(hacienda.conectado()).thenReturn(false);
        mvc.perform(post("/api/contingencia/reintentar").with(authentication(sesion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hacienda").exists());
        mvc.perform(post("/api/contingencia/reintentar").with(authentication(contador)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/contingencia/reintentar").with(authentication(auditor)))
                .andExpect(status().isForbidden());
    }

    ResultActions reenviar(int idDte, Authentication quien, String json) throws Exception {
        ResultActions r = mvc.perform(post("/api/dtes/" + idDte + "/reenviar").with(authentication(quien))
                .contentType(MediaType.APPLICATION_JSON).content(json));
        em.clear();
        return r;
    }

    @Test
    void unRechazadoSeCorrigeYSeReenviaConElMismoCodigo() throws Exception {
        when(hacienda.conectado()).thenReturn(true);
        String sello = "2026REENVIADO" + "0".repeat(27);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(rechazado("DOCUMENTO NO CUMPLE CON NORMATIVA", "Campo #/receptor/numDocumento")))
                .thenReturn(Optional.of(rechazado("DOCUMENTO NO CUMPLE CON NORMATIVA", "Campo #/receptor/numDocumento")))
                .thenReturn(Optional.of(procesado(sello)));
        String r = cobrar(ventaSencilla()).andExpect(jsonPath("$.dte.estado").value("RECHAZADO")).andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");
        String codigo = JsonPath.read(r, "$.dte.codigoGeneracion");

        reenviar(idDte, sesion, """
                {"receptor": {"nombre": "Ana Prueba", "tipoDocumento": "13", "numDocumento": "12345678-9", "correo": "no-es-correo"}}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.receptor-numero").value("Ese DUI no existe: revise el último dígito."))
                .andExpect(jsonPath("$.campos.receptor-correo").value("Ese correo no es válido."));
        reenviar(idDte, sesion, """
                {"receptor": {"nombre": "Ana Prueba", "tipoDocumento": "13", "numDocumento": null, "correo": null}}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.receptor-numero").exists());
        reenviar(idDte, auditor, "{}").andExpect(status().isForbidden());

        reenviar(idDte, sesion, """
                {"receptor": {"nombre": "Ana Prueba", "tipoDocumento": "13", "numDocumento": "123456789", "correo": null}}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.receptor-numero").value("Ese DUI no existe: revise el último dígito."));
        reenviar(idDte, sesion, """
                {"receptor": {"nombre": "Ana Prueba", "tipoDocumento": "13", "numDocumento": "123456784", "correo": null}}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADO"));
        reenviar(idDte, contador, """
                {"receptor": {"nombre": "Ana Prueba", "tipoDocumento": "13", "numDocumento": "12345678-4", "correo": "ana@ejemplo.com"}}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROCESADO"));
        ArgumentCaptor<String> enviado = ArgumentCaptor.forClass(String.class);
        verify(hacienda, times(3)).recibirDte(anyString(), eq("01"), anyInt(), eq(codigo), enviado.capture());
        assertEquals("123456784", JsonPath.read(enviado.getAllValues().get(1), "$.receptor.numDocumento"));
        String json = enviado.getAllValues().get(2);
        assertEquals("", EsquemasDte.errores(json));
        assertEquals("123456784", JsonPath.read(json, "$.receptor.numDocumento"));
        assertEquals("13", JsonPath.read(json, "$.receptor.tipoDocumento"));
        assertEquals("Ana Prueba", JsonPath.read(json, "$.receptor.nombre"));
        Map<String, Object> d = estadoDte(idDte);
        assertEquals("PROCESADO", d.get("estado"));
        assertEquals(sello, String.valueOf(d.get("sello_recibido")).trim());
        assertEquals(1L, contar("select count(*) from tb_dtes where id_dte = :d and receptor_num_documento = '123456784' and receptor_tipo_documento = '13'", "d", idDte));
        assertEquals(2L, contar("select count(*) from tb_bitacora where modulo = 'HACIENDA' and accion = 'REENVIAR' and entidad_id = :n",
                "n", JsonPath.read(r, "$.dte.numeroControl")));
        reenviar(idDte, sesion, "{\"receptor\": null}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"));
    }

    @Test
    void unCreditoFiscalRechazadoSeReenviaConLaFichaCorregida() throws Exception {
        when(hacienda.conectado()).thenReturn(true);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(rechazado("[receptor.nit] VALOR NO VALIDO", "Campo #/receptor/nit")))
                .thenReturn(Optional.of(procesado("2026CCFREENVIADO" + "0".repeat(24))));
        String r = cobrar(venta("03", conNit, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(jsonPath("$.dte.estado").value("RECHAZADO")).andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");

        jdbc.sql("update tb_clientes set nit = '06149876543210', nrc = '765432', razon_social = null where id_cliente = :c")
                .param("c", conNit).update();
        reenviar(idDte, sesion, "{\"receptor\": null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.cliente").value("Empresa no tiene razón social: complételos en Clientes."));
        jdbc.sql("update tb_clientes set razon_social = 'Empresa Corregida, S.A.' where id_cliente = :c").param("c", conNit).update();
        reenviar(idDte, sesion, "{\"receptor\": null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROCESADO"));

        ArgumentCaptor<String> enviado = ArgumentCaptor.forClass(String.class);
        verify(hacienda, times(2)).recibirDte(anyString(), eq("03"), anyInt(), anyString(), enviado.capture());
        String json = enviado.getAllValues().get(1);
        assertEquals("", EsquemasDte.errores(json));
        assertEquals("06149876543210", JsonPath.read(json, "$.receptor.nit"));
        assertEquals("765432", JsonPath.read(json, "$.receptor.nrc"));
        assertEquals("Empresa Corregida, S.A.", JsonPath.read(json, "$.receptor.nombre"));
        assertEquals(1L, contar("""
                select count(*) from tb_dtes
                 where id_dte = :d and receptor_num_documento = '06149876543210' and receptor_nrc = '765432'
                   and receptor_nombre = 'Empresa Corregida, S.A.'
                """, "d", idDte));
    }

    ResultActions emitirNuevo(int idDte, String json) throws Exception {
        return emitirNuevo(idDte, sesion, json);
    }

    ResultActions emitirNuevo(int idDte, Authentication quien, String json) throws Exception {
        ResultActions r = mvc.perform(post("/api/dtes/" + idDte + "/emitir-nuevo").with(authentication(quien))
                .contentType(MediaType.APPLICATION_JSON).content(json));
        em.clear();
        return r;
    }

    void vencerElPlazo(int idDte) {
        jdbc.sql("""
                update tb_dtes_transmisiones set enviado_en = now() - interval '25 hours', fh_procesamiento = now() - interval '25 hours'
                 where id_dte = :d
                """).param("d", idDte).update();
    }

    @Test
    void unCreditoFiscalRechazadoFueraDePlazoSeEmiteDeNuevo() throws Exception {
        when(hacienda.conectado()).thenReturn(true);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(rechazado("[receptor.nit] VALOR NO VALIDO", "Campo #/receptor/nit")))
                .thenReturn(Optional.of(procesado("2026CCFNUEVO" + "0".repeat(28))));
        String r = cobrar(venta("03", conNit, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(jsonPath("$.dte.estado").value("RECHAZADO")).andReturn().getResponse().getContentAsString();
        int idRechazado = JsonPath.read(r, "$.dte.idDte");
        int idVenta = JsonPath.read(r, "$.idVenta");
        String numeroRechazado = JsonPath.read(r, "$.dte.numeroControl");
        String codigoRechazado = JsonPath.read(r, "$.dte.codigoGeneracion");

        emitirNuevo(idRechazado, "{\"receptor\": null}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("EN_PLAZO"));

        vencerElPlazo(idRechazado);
        reenviar(idRechazado, sesion, "{\"receptor\": null}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("FUERA_DE_PLAZO"))
                .andExpect(jsonPath("$.mensaje").value("Venció el plazo para corregir este documento (24 h)."));
        mvc.perform(get("/api/dtes").param("fecha", Fechas.hoy().toString()).with(authentication(sesion)))
                .andExpect(jsonPath("$.rechazados[?(@.idDte == " + idRechazado + ")]").isNotEmpty());

        jdbc.sql("update tb_clientes set nit = '06149876543210', nrc = '765432' where id_cliente = :c").param("c", conNit).update();
        emitirNuevo(idRechazado, auditor, "{\"receptor\": null}").andExpect(status().isForbidden());
        String nuevo = emitirNuevo(idRechazado, contador, "{\"receptor\": null}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.tipoDte").value("03"))
                .andExpect(jsonPath("$.idVenta").value(idVenta))
                .andExpect(jsonPath("$.idDteRelacionado").value(idRechazado))
                .andExpect(jsonPath("$.reemplazaA.idDte").value(idRechazado))
                .andExpect(jsonPath("$.reemplazaA.numeroControl").value(numeroRechazado))
                .andExpect(jsonPath("$.totalPagar").value(35.00))
                .andReturn().getResponse().getContentAsString();
        int idNuevo = JsonPath.read(nuevo, "$.idDte");
        assertNotEquals(numeroRechazado, JsonPath.read(nuevo, "$.numeroControl"));
        assertNotEquals(codigoRechazado, JsonPath.read(nuevo, "$.codigoGeneracion"));

        ArgumentCaptor<String> enviado = ArgumentCaptor.forClass(String.class);
        verify(hacienda, times(2)).recibirDte(anyString(), eq("03"), anyInt(), anyString(), enviado.capture());
        String json = enviado.getAllValues().get(1);
        assertEquals("", EsquemasDte.errores(json), json);
        assertEquals("06149876543210", JsonPath.read(json, "$.receptor.nit"));
        assertEquals((String) JsonPath.read(nuevo, "$.codigoGeneracion"), JsonPath.read(json, "$.identificacion.codigoGeneracion"));

        detalle(idRechazado)
                .andExpect(jsonPath("$.estado").value("RECHAZADO"))
                .andExpect(jsonPath("$.emitidoDeNuevo.idDte").value(idNuevo))
                .andExpect(jsonPath("$.rechazo.corregirHasta").isNotEmpty());
        mvc.perform(get("/api/dtes").param("fecha", Fechas.hoy().toString()).with(authentication(sesion)))
                .andExpect(jsonPath("$.rechazados[?(@.idDte == " + idRechazado + ")]").isEmpty());
        emitirNuevo(idRechazado, "{\"receptor\": null}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"));
        reenviar(idRechazado, sesion, "{\"receptor\": null}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("FUERA_DE_PLAZO"));
        emitirNuevo(idNuevo, "{\"receptor\": null}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"));
    }

    @Test
    void unaNotaDeCreditoRechazadaSeReenviaConLaFichaCorregida() throws Exception {
        int idCcf = cobrarYDarElDte(venta("03", conNit, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)));
        sellar(idCcf);
        when(hacienda.conectado()).thenReturn(true);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(rechazado("[receptor.numDocumento] VALOR NO VALIDO", "Campo #/receptor/numDocumento")))
                .thenReturn(Optional.of(procesado("2026NCREENVIADA" + "0".repeat(25))));
        int idNc = JsonPath.read(notaCredito(idCcf, administradora, nc("Descuento no aplicado.", lineaNc(lineasDe(idCcf).get(0), 1), efectivo, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RECHAZADO"))
                .andReturn().getResponse().getContentAsString(), "$.idDte");

        jdbc.sql("update tb_clientes set nit = '06149876543210', nrc = '765432' where id_cliente = :c").param("c", conNit).update();
        reenviar(idNc, sesion, "{\"receptor\": null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROCESADO"));

        ArgumentCaptor<String> enviado = ArgumentCaptor.forClass(String.class);
        verify(hacienda, times(2)).recibirDte(anyString(), eq("05"), anyInt(), anyString(), enviado.capture());
        String json = enviado.getAllValues().get(1);
        assertEquals("", EsquemasDte.errores(json), json);
        assertEquals("36", JsonPath.read(json, "$.receptor.tipoDocumento"));
        assertEquals("06149876543210", JsonPath.read(json, "$.receptor.numDocumento"));
        assertEquals("765432", JsonPath.read(json, "$.receptor.nrc"));
        assertEquals(1L, contar("""
                select count(*) from tb_dtes
                 where id_dte = :d and receptor_tipo_documento = '36' and receptor_num_documento = '06149876543210' and receptor_nrc = '765432'
                """, "d", idNc));
    }

    @Test
    void elDuiDeLaClientaVaConTipo13YNueveDigitos() throws Exception {
        int conDui = insertar("""
                insert into tb_clientes (nombre, apellido, telefono, tipo_documento, num_documento)
                values ('Rosa', :a, '7000-0002', '13', '87654321-0') returning id_cliente
                """, "a", "POS " + sufijo);
        String r = cobrar(venta("01", conDui, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");
        String json = jdbc.sql("select json_dte::text from tb_dtes where id_dte = :d").param("d", idDte).query(String.class).single();
        assertEquals("", EsquemasDte.errores(json));
        assertEquals("13", JsonPath.read(json, "$.receptor.tipoDocumento"));
        assertEquals("876543210", JsonPath.read(json, "$.receptor.numDocumento"));
        assertEquals(1L, contar("select count(*) from tb_dtes where id_dte = :d and receptor_tipo_documento = '13' and receptor_num_documento = '876543210'",
                "d", idDte));
        byte[] pdf = pdfs.generar(dteConsulta.obtener(idDte), Map.of((short) 59, "Unidad"));
        String texto = new com.lowagie.text.pdf.parser.PdfTextExtractor(new com.lowagie.text.pdf.PdfReader(pdf)).getTextFromPage(1);
        assertTrue(texto.contains("87654321-0"), texto);
    }

    ResultActions correo(int idDte, Authentication quien, String json) throws Exception {
        return mvc.perform(post("/api/dtes/" + idDte + "/correo").with(authentication(quien))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void elDocumentoSeMandaPorCorreoConElPdfYElJson() throws Exception {
        when(hacienda.conectado()).thenReturn(true);
        String sello = "2026CORREO" + "0".repeat(30);
        when(hacienda.recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString()))
                .thenReturn(Optional.of(procesado(sello)))
                .thenReturn(Optional.of(rechazado("NO VÁLIDO", "Campo de prueba")));
        String r = cobrar(ventaSencilla()).andExpect(jsonPath("$.dte.estado").value("PROCESADO")).andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");
        String numeroControl = JsonPath.read(r, "$.dte.numeroControl");
        String codigo = JsonPath.read(r, "$.dte.codigoGeneracion");

        correo(idDte, sesion, "{\"correo\": null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.correo").value("Escriba el correo."));
        correo(idDte, sesion, "{\"correo\": \"no-es-correo\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.correo").value("Ese correo no es válido."));
        correo(idDte, sesion, "{\"correo\": \"ana@ejemplo.com\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("CORREO_NO_DISPONIBLE"));
        correo(idDte, auditor, "{}").andExpect(status().isForbidden());

        when(envio.disponible()).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("caído")).when(envio)
                .enviar(anyString(), anyString(), anyString(), anyString(), anyList());
        correo(idDte, sesion, "{\"correo\": \"ana@ejemplo.com\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("CORREO_NO_DISPONIBLE"));
        assertEquals(0L, contar("select count(*) from tb_dtes where id_dte = :d and correo_enviado_en is not null", "d", idDte));

        org.mockito.Mockito.reset(envio);
        when(envio.disponible()).thenReturn(true);
        correo(idDte, contador, "{\"correo\": \"ana@ejemplo.com\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("ana@ejemplo.com"))
                .andExpect(jsonPath("$.correoEnviadoEn").isNotEmpty());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EnvioCorreo.Adjunto>> adjuntos = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(envio).enviar(eq("ana@ejemplo.com"), anyString(), org.mockito.ArgumentMatchers.contains(numeroControl), texto.capture(),
                adjuntos.capture());
        assertEquals(true, texto.getValue().contains("consultaPublica?ambiente="));
        assertEquals(true, texto.getValue().contains(sello));
        EnvioCorreo.Adjunto pdf = adjuntos.getValue().get(0);
        EnvioCorreo.Adjunto json = adjuntos.getValue().get(1);
        assertEquals(numeroControl + ".pdf", pdf.nombre());
        assertEquals("%PDF", new String(pdf.contenido(), 0, 4, java.nio.charset.StandardCharsets.ISO_8859_1));
        assertEquals(codigo + ".json", json.nombre());
        String entregado = new String(json.contenido(), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(codigo, JsonPath.read(entregado, "$.identificacion.codigoGeneracion"));
        assertEquals(sello, JsonPath.read(entregado, "$.selloRecibido"));
        assertEquals(1L, contar("select count(*) from tb_dtes where id_dte = :d and correo_enviado_en is not null", "d", idDte));

        String rechazada = cobrar(ventaSencilla()).andExpect(jsonPath("$.dte.estado").value("RECHAZADO")).andReturn().getResponse().getContentAsString();
        correo(JsonPath.read(rechazada, "$.dte.idDte"), sesion, "{\"correo\": \"ana@ejemplo.com\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("ESTADO_INVALIDO"));
    }

    @Test
    void elPdfDelCreditoFiscalSeArma() throws Exception {
        String r = cobrar(venta("03", conNit, null, "0", null, servicio(corte, "35.00", karla), pago(efectivo, "35.00", null, null)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");
        byte[] pdf = pdfs.generar(dteConsulta.obtener(idDte), Map.of((short) 59, "Unidad"));
        assertEquals("%PDF", new String(pdf, 0, 4, java.nio.charset.StandardCharsets.ISO_8859_1));
        assertEquals(true, pdf.length > 2000);
    }

    @Test
    void sinCredencialesNoSeTransmite() throws Exception {
        when(hacienda.conectado()).thenReturn(false);
        String r = cobrar(ventaSencilla())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dte.estado").value("PENDIENTE"))
                .andReturn().getResponse().getContentAsString();
        int idDte = JsonPath.read(r, "$.dte.idDte");
        assertEquals(0L, ((Number) estadoDte(idDte).get("intentos")).longValue());
        verify(hacienda, never()).recibirDte(anyString(), anyString(), anyInt(), anyString(), anyString());
    }
}

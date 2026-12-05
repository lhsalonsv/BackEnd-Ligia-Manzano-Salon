package com.ligiamanzano.salon.facturacion;

import com.ligiamanzano.salon.facturacion.firma.FirmadorDte;
import com.ligiamanzano.salon.facturacion.hacienda.HaciendaClient;
import com.ligiamanzano.salon.facturacion.hacienda.HaciendaTokenService;
import com.ligiamanzano.salon.facturacion.hacienda.RespuestaHacienda;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class FirmaYHaciendaTest {

    static final String CLAVE = "clave-de-prueba";
    static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir Path carpeta;
    KeyPair par;
    Path certificado;
    HttpServer servidor;
    final List<String> rutas = new ArrayList<>();
    final List<String> autorizaciones = new ArrayList<>();
    final AtomicInteger tokensEntregados = new AtomicInteger();
    volatile int vencerPrimerEnvio;
    volatile String cuerpoRecibido;

    @BeforeEach
    void preparar() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        par = g.generateKeyPair();
        certificado = carpeta.resolve("certificado_mh.crt");
        Files.writeString(certificado, certificado(true, sha512(CLAVE)));
    }

    @AfterEach
    void detener() {
        if (servidor != null) servidor.stop(0);
    }

    String certificado(boolean activo, String hash) {
        String b64 = Base64.getMimeEncoder().encodeToString(par.getPrivate().getEncoded());
        String pub = Base64.getEncoder().encodeToString(par.getPublic().getEncoded());
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <CertificadoMH><_id>prueba</_id><nit>06140000000000</nit>
                <publicKey><keyType>PUBLIC</keyType><algorithm>RSA</algorithm><encodied>%s</encodied><format>X.509</format><clave>%s</clave></publicKey>
                <privateKey><keyType>PRIVATE</keyType><algorithm>RSA</algorithm><encodied>%s</encodied><format>PKCS#8</format><clave>%s</clave></privateKey>
                <activo>%s</activo></CertificadoMH>
                """.formatted(pub, hash, b64, hash.toUpperCase(), activo);
    }

    static String sha512(String s) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void firmaComoElFirmadorDeHacienda() throws Exception {
        FirmadorDte f = new FirmadorDte(certificado.toString(), CLAVE);
        assertTrue(f.disponible());
        assertEquals("06140000000000", f.nit());
        String dte = "{\"identificacion\":{\"version\":1,\"tipoDte\":\"01\"},\"receptor\":{\"nombre\":\"Peñate Ávila\"}}";
        String[] partes = f.firmar(dte).split("\\.");
        assertEquals(3, partes.length);
        assertEquals("{\"alg\":\"RS512\"}", new String(Base64.getUrlDecoder().decode(partes[0]), StandardCharsets.UTF_8));
        assertEquals(dte, new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8));
        Signature v = Signature.getInstance("SHA512withRSA");
        v.initVerify(par.getPublic());
        v.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(v.verify(Base64.getUrlDecoder().decode(partes[2])));
    }

    @Test
    void sinCertificadoOConClaveEquivocadaNoFirma() throws Exception {
        assertFalse(new FirmadorDte("", CLAVE).disponible());
        assertFalse(new FirmadorDte(certificado.toString(), "").disponible());
        assertFalse(new FirmadorDte(certificado.toString(), "otra-clave").disponible());
        assertFalse(new FirmadorDte(carpeta.resolve("no-existe.crt").toString(), CLAVE).disponible());
        Path inactivo = carpeta.resolve("inactivo.crt");
        Files.writeString(inactivo, certificado(false, sha512(CLAVE)));
        assertFalse(new FirmadorDte(inactivo.toString(), CLAVE).disponible());
        Path roto = carpeta.resolve("roto.crt");
        Files.writeString(roto, "no es xml");
        FirmadorDte f = new FirmadorDte(roto.toString(), CLAVE);
        assertFalse(f.disponible());
        assertThrows(IllegalStateException.class, () -> f.firmar("{}"));
    }

    HaciendaClient cliente(String usuario, String clave) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", this::responder);
        servidor.start();
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        HaciendaTokenService tokens = new HaciendaTokenService(JSON, usuario, clave, url, "http://127.0.0.1:1");
        return new HaciendaClient(new FirmadorDte(certificado.toString(), CLAVE), tokens, JSON);
    }

    void responder(HttpExchange x) throws IOException {
        String ruta = x.getRequestURI().getPath();
        String cuerpo = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        rutas.add(ruta);
        int estado;
        String respuesta;
        if (ruta.equals("/seguridad/auth")) {
            boolean bien = cuerpo.contains("user=06140000000000") && cuerpo.contains("pwd=api-prueba")
                    && "salon-api".equals(x.getRequestHeaders().getFirst("User-Agent"));
            estado = bien ? 200 : 401;
            respuesta = bien
                    ? "{\"status\":\"OK\",\"body\":{\"user\":\"06140000000000\",\"token\":\"Bearer tok" + tokensEntregados.incrementAndGet() + "\"}}"
                    : "{\"status\":\"ERROR\",\"body\":{\"message\":\"Usuario o contraseña incorrectos\"}}";
        } else {
            autorizaciones.add(x.getRequestHeaders().getFirst("Authorization"));
            cuerpoRecibido = cuerpo;
            if (vencerPrimerEnvio-- > 0) {
                estado = 401;
                respuesta = "";
            } else if (cuerpo.contains("\"tipoDte\":\"03\"")) {
                estado = 400;
                respuesta = """
                        {"version":2,"ambiente":"00","versionApp":2,"estado":"RECHAZADO","codigoGeneracion":"X",
                         "selloRecibido":null,"fhProcesamiento":"04/12/2026 18:05:09","clasificaMsg":"99","codigoMsg":"004",
                         "descripcionMsg":"[identificacion.codigoGeneracion] YA EXISTE UN REGISTRO CON ESE VALOR",
                         "observaciones":["Campo receptor.nrc no válido"]}""";
            } else if (cuerpo.contains("\"tipoDte\":\"14\"")) {
                estado = 503;
                respuesta = "<html>Servicio no disponible</html>";
            } else {
                estado = 200;
                respuesta = """
                        {"version":2,"ambiente":"00","versionApp":2,"estado":"PROCESADO","codigoGeneracion":"X",
                         "selloRecibido":"2026ABCDEF0123456789","fhProcesamiento":"04/12/2026 18:05:09","clasificaMsg":"10",
                         "codigoMsg":"001","descripcionMsg":"RECIBIDO","observaciones":[]}""";
            }
        }
        byte[] b = respuesta.getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(estado, b.length == 0 ? -1 : b.length);
        if (b.length > 0) x.getResponseBody().write(b);
        x.close();
    }

    @Test
    void transmiteConTokenYLeeLaRespuesta() throws Exception {
        HaciendaClient h = cliente("0614-0000000000", "api-prueba");
        assertTrue(h.conectado());
        Optional<RespuestaHacienda> r = h.recibirDte("00", "01", 1, "ABC-123", "{\"identificacion\":{\"version\":1}}");
        assertTrue(r.isPresent());
        assertTrue(r.get().procesado());
        assertEquals("2026ABCDEF0123456789", r.get().selloRecibido());
        assertEquals("2026-12-04T18:05:09-06:00", r.get().fhProcesamiento().toString());
        assertEquals(List.of("/seguridad/auth", "/fesv/recepciondte"), rutas);
        assertEquals("Bearer tok1", autorizaciones.get(0));
        JsonNode enviado = JSON.readTree(cuerpoRecibido);
        assertEquals("00", enviado.path("ambiente").asString());
        assertEquals("01", enviado.path("tipoDte").asString());
        assertEquals(1, enviado.path("version").asInt());
        assertEquals("ABC-123", enviado.path("codigoGeneracion").asString());
        assertEquals(enviado.path("documento").asString(), r.get().documentoFirmado());

        h.recibirDte("00", "01", 1, "ABC-124", "{}");
        assertEquals(1, tokensEntregados.get());

        RespuestaHacienda rechazo = h.recibirDte("00", "03", 3, "ABC-125", "{}").orElseThrow();
        assertFalse(rechazo.procesado());
        assertEquals(400, rechazo.httpStatus());
        assertEquals("004", rechazo.codigoMsg());
        assertNull(rechazo.selloRecibido());
        assertEquals(List.of("Campo receptor.nrc no válido"), rechazo.observaciones());

        assertTrue(h.recibirDte("00", "14", 1, "ABC-126", "{}").isEmpty());
    }

    @Test
    void siElTokenVencePideOtroUnaVez() throws Exception {
        HaciendaClient h = cliente("06140000000000", "api-prueba");
        vencerPrimerEnvio = 1;
        assertTrue(h.recibirDte("00", "01", 1, "ABC-200", "{}").orElseThrow().procesado());
        assertEquals(List.of("Bearer tok1", "Bearer tok2"), autorizaciones);

        vencerPrimerEnvio = 5;
        assertTrue(h.recibirDte("00", "01", 1, "ABC-201", "{}").isEmpty());
    }

    @Test
    void anulaConElEventoFirmado() throws Exception {
        HaciendaClient h = cliente("06140000000000", "api-prueba");
        RespuestaHacienda r = h.anular("00", "{\"identificacion\":{\"version\":2,\"ambiente\":\"00\"}}").orElseThrow();
        assertTrue(r.procesado());
        assertEquals("/fesv/anulardte", rutas.get(1));
        JsonNode enviado = JSON.readTree(cuerpoRecibido);
        assertEquals(2, enviado.path("version").asInt());
        assertTrue(enviado.path("tipoDte").isMissingNode());
        assertEquals(3, enviado.path("documento").asString().split("\\.").length);
    }

    @Test
    void sinCredencialesOConClaveDeApiEquivocadaNoTransmite() throws Exception {
        assertFalse(cliente("", "").conectado());
        detener();
        HaciendaClient h = cliente("06140000000000", "equivocada");
        assertTrue(h.conectado());
        assertTrue(h.recibirDte("00", "01", 1, "ABC-300", "{}").isEmpty());
        assertEquals(List.of("/seguridad/auth"), rutas);
    }
}

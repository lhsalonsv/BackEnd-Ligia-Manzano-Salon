package com.ligiamanzano.salon.facturacion.hacienda;

import com.ligiamanzano.salon.common.util.Fechas;
import com.ligiamanzano.salon.facturacion.firma.FirmadorDte;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Component
public class HaciendaClient {

    private static final DateTimeFormatter FECHA_HACIENDA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final int VERSION_EVENTO = 2;

    private final FirmadorDte firmador;
    private final HaciendaTokenService tokens;
    private final JsonMapper json;
    private final RestClient http = HaciendaTokenService.cliente();

    public HaciendaClient(FirmadorDte firmador, HaciendaTokenService tokens, JsonMapper json) {
        this.firmador = firmador;
        this.tokens = tokens;
        this.json = json;
    }

    public boolean conectado() {
        return tokens.configurado() && firmador.disponible();
    }

    public Optional<RespuestaHacienda> recibirDte(String ambiente, String tipoDte, int version, String codigoGeneracion, String json) {
        if (!conectado()) return Optional.empty();
        String firmado = firmador.firmar(json);
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("ambiente", ambiente);
        cuerpo.put("idEnvio", 1);
        cuerpo.put("version", version);
        cuerpo.put("tipoDte", tipoDte);
        cuerpo.put("documento", firmado);
        cuerpo.put("codigoGeneracion", codigoGeneracion);
        return enviar(ambiente, "/fesv/recepciondte", cuerpo, firmado);
    }

    public Optional<RespuestaHacienda> anular(String ambiente, String evento) {
        if (!conectado()) return Optional.empty();
        String firmado = firmador.firmar(evento);
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("ambiente", ambiente);
        cuerpo.put("idEnvio", 1);
        cuerpo.put("version", versionEvento(evento));
        cuerpo.put("documento", firmado);
        return enviar(ambiente, "/fesv/anulardte", cuerpo, firmado);
    }

    public Optional<RespuestaHacienda> consultar(String ambiente, String tipoDte, String codigoGeneracion) {
        if (!conectado()) return Optional.empty();
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("nitEmisor", firmador.nit());
        cuerpo.put("tdte", tipoDte);
        cuerpo.put("codigoGeneracion", codigoGeneracion);
        return enviar(ambiente, "/fesv/recepcion/consultadte/", cuerpo, null);
    }

    public record RespuestaEvento(Integer httpStatus, String estado, String selloRecibido, OffsetDateTime fechaHora, String mensaje,
                                  List<String> observaciones, String documentoFirmado) {
        public boolean recibido() {
            return "RECIBIDO".equals(estado);
        }
    }

    public record RespuestaLote(Integer httpStatus, String estado, String idEnvio, String codigoLote, String codigoMsg,
                                String descripcionMsg) {
        public boolean recibido() {
            return "RECIBIDO".equals(estado) && codigoLote != null;
        }
    }

    public boolean enLinea(String ambiente) {
        if (!conectado()) return false;
        tokens.olvidar(ambiente);
        return tokens.token(ambiente).isPresent();
    }

    public Optional<RespuestaEvento> contingencia(String ambiente, String evento) {
        if (!conectado()) return Optional.empty();
        String firmado = firmador.firmar(evento);
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("nit", firmador.nit());
        cuerpo.put("documento", firmado);
        return llamar(ambiente, "/fesv/contingencia", cuerpo).flatMap(r -> {
            JsonNode n = arbol(r.cuerpo());
            if (n == null || texto(n, "estado") == null) return Optional.empty();
            return Optional.of(new RespuestaEvento(r.estado(), texto(n, "estado"), texto(n, "selloRecibido"),
                    fecha(texto(n, "fechaHora")), texto(n, "mensaje"), observaciones(n), firmado));
        });
    }

    public Optional<RespuestaLote> lote(String ambiente, int version, String idEnvio, List<String> documentosFirmados) {
        if (!conectado()) return Optional.empty();
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("ambiente", ambiente);
        cuerpo.put("idEnvio", idEnvio);
        cuerpo.put("version", version);
        cuerpo.put("nitEmisor", firmador.nit());
        cuerpo.put("documentos", documentosFirmados);
        return llamar(ambiente, "/fesv/recepcionlote/", cuerpo).flatMap(r -> {
            JsonNode n = arbol(r.cuerpo());
            if (n == null || texto(n, "estado") == null) return Optional.empty();
            return Optional.of(new RespuestaLote(r.estado(), texto(n, "estado"), texto(n, "idEnvio"), texto(n, "codigoLote"),
                    texto(n, "codigoMsg"), texto(n, "descripcionMsg")));
        });
    }

    public Optional<Map<String, RespuestaHacienda>> consultarLote(String ambiente, String codigoLote) {
        if (!conectado()) return Optional.empty();
        return llamar(ambiente, "/fesv/recepcion/consultadtelote/" + codigoLote, null).flatMap(r -> {
            JsonNode n = arbol(r.cuerpo());
            if (n == null || r.estado() >= 500) return Optional.empty();
            Map<String, RespuestaHacienda> resultados = new LinkedHashMap<>();
            for (String lista : List.of("procesados", "rechazados")) {
                for (JsonNode d : n.path(lista)) {
                    String codigo = texto(d, "codigoGeneracion");
                    leer(r.estado(), d.toString(), null).ifPresent(x -> {
                        if (codigo != null) resultados.put(codigo.toUpperCase(java.util.Locale.ROOT), x);
                    });
                }
            }
            return Optional.of(resultados);
        });
    }

    private record Http(int estado, String cuerpo) {}

    private Optional<Http> llamar(String ambiente, String ruta, Map<String, Object> cuerpo) {
        for (int intento = 0; intento < 2; intento++) {
            Optional<String> token = tokens.token(ambiente);
            if (token.isEmpty()) return Optional.empty();
            try {
                RestClient.RequestHeadersSpec<?> peticion = cuerpo == null
                        ? http.get().uri(tokens.url(ambiente) + ruta).header(HttpHeaders.AUTHORIZATION, token.get())
                        : http.post().uri(tokens.url(ambiente) + ruta).header(HttpHeaders.AUTHORIZATION, token.get())
                                .contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(cuerpo));
                ResponseEntity<byte[]> r = peticion.retrieve().onStatus(s -> true, (p, respuesta) -> {}).toEntity(byte[].class);
                int estado = r.getStatusCode().value();
                if ((estado == 401 || estado == 403) && intento == 0) {
                    tokens.olvidar(ambiente);
                    continue;
                }
                return Optional.of(new Http(estado, r.getBody() == null ? null : new String(r.getBody(), StandardCharsets.UTF_8)));
            } catch (RestClientException e) {
                log.warn("Hacienda no respondió en {}: {}", ruta, e.getMessage());
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private Optional<RespuestaHacienda> enviar(String ambiente, String ruta, Map<String, Object> cuerpo, String firmado) {
        return llamar(ambiente, ruta, cuerpo).flatMap(r -> {
            Optional<RespuestaHacienda> respuesta = leer(r.estado(), r.cuerpo(), firmado);
            if (respuesta.isEmpty()) log.warn("Hacienda respondió {} sin resultado en {}", r.estado(), ruta);
            return respuesta;
        });
    }

    private JsonNode arbol(String cuerpo) {
        if (cuerpo == null || cuerpo.isBlank()) return null;
        try {
            return json.readTree(cuerpo);
        } catch (JacksonException e) {
            return null;
        }
    }

    private static List<String> observaciones(JsonNode r) {
        List<String> lista = new ArrayList<>();
        r.path("observaciones").forEach(o -> lista.add(o.asString("")));
        return lista;
    }

    Optional<RespuestaHacienda> leer(int httpStatus, String cuerpo, String firmado) {
        if (cuerpo == null || cuerpo.isBlank()) return Optional.empty();
        JsonNode r;
        try {
            r = json.readTree(cuerpo);
        } catch (JacksonException e) {
            return Optional.empty();
        }
        String estado = texto(r, "estado");
        if (estado == null) return Optional.empty();
        List<String> observaciones = new ArrayList<>();
        r.path("observaciones").forEach(o -> observaciones.add(o.asString("")));
        return Optional.of(new RespuestaHacienda(httpStatus, estado, texto(r, "selloRecibido"), fecha(texto(r, "fhProcesamiento")),
                texto(r, "clasificaMsg"), texto(r, "codigoMsg"), texto(r, "descripcionMsg"), observaciones, firmado));
    }

    private int versionEvento(String evento) {
        try {
            return json.readTree(evento).path("identificacion").path("version").asInt(VERSION_EVENTO);
        } catch (JacksonException e) {
            return VERSION_EVENTO;
        }
    }

    private static String texto(JsonNode r, String campo) {
        JsonNode n = r.get(campo);
        if (n == null || n.isNull()) return null;
        String s = n.asString("").trim();
        return s.isEmpty() ? null : s;
    }

    private static OffsetDateTime fecha(String valor) {
        if (valor == null) return null;
        try {
            return LocalDateTime.parse(valor, FECHA_HACIENDA).atZone(Fechas.ZONA).toOffsetDateTime();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}

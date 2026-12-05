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

    private Optional<RespuestaHacienda> enviar(String ambiente, String ruta, Map<String, Object> cuerpo, String firmado) {
        for (int intento = 0; intento < 2; intento++) {
            Optional<String> token = tokens.token(ambiente);
            if (token.isEmpty()) return Optional.empty();
            try {
                ResponseEntity<byte[]> r = http.post().uri(tokens.url(ambiente) + ruta)
                        .header(HttpHeaders.AUTHORIZATION, token.get())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(json.writeValueAsString(cuerpo))
                        .retrieve()
                        .onStatus(s -> true, (peticion, respuesta) -> {})
                        .toEntity(byte[].class);
                int estado = r.getStatusCode().value();
                if ((estado == 401 || estado == 403) && intento == 0) {
                    tokens.olvidar(ambiente);
                    continue;
                }
                Optional<RespuestaHacienda> respuesta = leer(estado, r.getBody() == null ? null : new String(r.getBody(), StandardCharsets.UTF_8), firmado);
                if (respuesta.isEmpty()) log.warn("Hacienda respondió {} sin resultado en {}", estado, ruta);
                return respuesta;
            } catch (RestClientException e) {
                log.warn("Hacienda no respondió en {}: {}", ruta, e.getMessage());
                return Optional.empty();
            }
        }
        return Optional.empty();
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

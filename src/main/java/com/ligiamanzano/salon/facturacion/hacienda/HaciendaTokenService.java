package com.ligiamanzano.salon.facturacion.hacienda;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class HaciendaTokenService {

    public static final String PRODUCCION = "01";
    static final String AGENTE = "salon-api";
    private static final Duration VIGENCIA = Duration.ofHours(23);

    private final RestClient http;
    private final JsonMapper json;
    private final String usuario;
    private final String clave;
    private final String urlPruebas;
    private final String urlProduccion;
    private final Map<String, Token> tokens = new ConcurrentHashMap<>();

    private record Token(String valor, Instant vence) {}

    public HaciendaTokenService(JsonMapper json,
                                @Value("${hacienda.usuario:}") String usuario,
                                @Value("${hacienda.clave-api:}") String clave,
                                @Value("${hacienda.url-pruebas:https://apitest.dtes.mh.gob.sv}") String urlPruebas,
                                @Value("${hacienda.url-produccion:https://api.dtes.mh.gob.sv}") String urlProduccion) {
        this.json = json;
        this.usuario = usuario == null ? "" : usuario.replace("-", "").trim();
        this.clave = clave == null ? "" : clave;
        this.urlPruebas = urlPruebas;
        this.urlProduccion = urlProduccion;
        this.http = cliente();
    }

    static RestClient cliente() {
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(30));
        return RestClient.builder().requestFactory(fabrica).defaultHeader(HttpHeaders.USER_AGENT, AGENTE).build();
    }

    public boolean configurado() {
        return !usuario.isEmpty() && !clave.isEmpty();
    }

    public String url(String ambiente) {
        return PRODUCCION.equals(ambiente) ? urlProduccion : urlPruebas;
    }

    public Optional<String> token(String ambiente) {
        Token t = tokens.get(ambiente);
        if (t != null && t.vence().isAfter(Instant.now())) return Optional.of(t.valor());
        return pedir(ambiente);
    }

    public void olvidar(String ambiente) {
        tokens.remove(ambiente);
    }

    private synchronized Optional<String> pedir(String ambiente) {
        //Se revisa otra vez: si otro hilo ya pidió el token mientras este esperaba, se usa ese
        Token t = tokens.get(ambiente);
        if (t != null && t.vence().isAfter(Instant.now())) return Optional.of(t.valor());
        MultiValueMap<String, String> datos = new LinkedMultiValueMap<>();
        datos.add("user", usuario);
        datos.add("pwd", clave);
        try {
            byte[] bytes = http.post().uri(url(ambiente) + "/seguridad/auth")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(datos)
                    .retrieve()
                    .onStatus(s -> true, (peticion, respuesta) -> {})
                    .body(byte[].class);
            String cuerpo = bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
            JsonNode r = cuerpo == null ? null : json.readTree(cuerpo);
            String valor = r == null ? "" : r.path("body").path("token").asString("");
            if (!"OK".equalsIgnoreCase(r == null ? "" : r.path("status").asString("")) || valor.isBlank()) {
                log.error("Hacienda no entregó el token (ambiente {}): {}", ambiente,
                        r == null ? "sin respuesta" : r.path("body").path("message").asString(r.path("status").asString("")));
                return Optional.empty();
            }
            if (!valor.startsWith("Bearer ")) valor = "Bearer " + valor;
            tokens.put(ambiente, new Token(valor, Instant.now().plus(VIGENCIA)));
            return Optional.of(valor);
        } catch (RestClientException | tools.jackson.core.JacksonException e) {
            log.warn("No se pudo pedir el token a Hacienda (ambiente {}): {}", ambiente, e.getMessage());
            return Optional.empty();
        }
    }
}

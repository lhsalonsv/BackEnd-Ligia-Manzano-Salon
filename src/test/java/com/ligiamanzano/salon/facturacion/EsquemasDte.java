package com.ligiamanzano.salon.facturacion;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class EsquemasDte {

    private static final Map<String, String> ARCHIVOS = Map.of(
            "01-2", "fe-f-v2.json",
            "03-4", "fe-ccf-v4.json",
            "05-4", "fe-nc-v4.json");
    private static final String INVALIDACION = "invalidacion-schema-v3.json";
    private static final String CONTINGENCIA = "contingencia-schema-v4.json";
    private static final ObjectMapper LECTOR = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final JsonSchemaFactory FABRICA = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
    private static final Map<String, JsonSchema> CARGADOS = new ConcurrentHashMap<>();

    private EsquemasDte() {}

    public static String errores(String jsonDte) throws Exception {
        JsonNode dte = LECTOR.readTree(jsonDte);
        String clave = dte.path("identificacion").path("tipoDte").asText() + "-" + dte.path("identificacion").path("version").asText();
        String archivo = ARCHIVOS.get(clave);
        if (archivo == null) return "Sin esquema para tipoDte-version " + clave;
        return validar(dte, archivo);
    }

    public static String erroresDeInvalidacion(String jsonEvento) throws Exception {
        return validar(LECTOR.readTree(jsonEvento), INVALIDACION);
    }

    public static String erroresDeContingencia(String jsonEvento) throws Exception {
        return validar(LECTOR.readTree(jsonEvento), CONTINGENCIA);
    }

    private static String validar(JsonNode dte, String archivo) {
        JsonSchema esquema = CARGADOS.computeIfAbsent(archivo, EsquemasDte::cargar);
        StringBuilder texto = new StringBuilder();
        for (ValidationMessage m : esquema.validate(dte)) texto.append(m.getMessage()).append('\n');
        return texto.toString();
    }

    private static JsonSchema cargar(String archivo) {
        try (InputStream entrada = EsquemasDte.class.getResourceAsStream("/esquemas_dte/" + archivo)) {
            return FABRICA.getSchema(entrada);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo leer el esquema " + archivo, e);
        }
    }
}

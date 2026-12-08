package com.ligiamanzano.salon.common.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    //Para errores en las líneas de una compra, debe llegar al frontend como campos.detalle y no lista[índice].campo
    private static final Pattern CAMPO_DE_LINEA = Pattern.compile("^(\\w+)\\[(\\d+)]\\..+$");

    @ExceptionHandler(CredencialesInvalidasException.class)
    public ResponseEntity<Map<String, Object>> credenciales(CredencialesInvalidasException e) {
        return error(HttpStatus.UNAUTHORIZED, e.getMessage(), "CREDENCIALES_INVALIDAS", null);
    }

    @ExceptionHandler(OperacionInvalidaException.class)
    public ResponseEntity<Map<String, Object>> operacion(OperacionInvalidaException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage(), e.getCodigo(), e.getCampos());
    }

    @ExceptionHandler(ConflictoException.class)
    public ResponseEntity<Map<String, Object>> conflicto(ConflictoException e) {
        ResponseEntity<Map<String, Object>> respuesta = error(HttpStatus.CONFLICT, e.getMessage(), e.getCodigo(), e.getCampos());
        if (e.getExtra() != null) respuesta.getBody().putAll(e.getExtra());
        return respuesta;
    }

    @ExceptionHandler(SinPermisoException.class)
    public ResponseEntity<Map<String, Object>> sinPermiso(SinPermisoException e) {
        return error(HttpStatus.FORBIDDEN, e.getMessage(), "SIN_PERMISO", null);
    }

    @ExceptionHandler(ServicioNoDisponibleException.class)
    public ResponseEntity<Map<String, Object>> noDisponible(ServicioNoDisponibleException e) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e.getCodigo(), null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> integridad(DataIntegrityViolationException e) {
        String estado = e.getMostSpecificCause() instanceof SQLException sql ? sql.getSQLState() : null;
        if ("23505".equals(estado)) {
            return error(HttpStatus.CONFLICT, "Ese dato ya está registrado.", "DUPLICADO", null);
        }
        if ("23503".equals(estado)) {
            return error(HttpStatus.CONFLICT, "El dato hace referencia a algo que no existe o está en uso.", "REFERENCIA_INVALIDA", null);
        }
        if ("23P01".equals(estado)) {
            return error(HttpStatus.CONFLICT, "La estilista ya tiene otro servicio en ese horario.", "HORARIO_OCUPADO", null);
        }
        if ("23514".equals(estado)) {
            return error(HttpStatus.BAD_REQUEST, "Algún dato no cumple las reglas.", "DATOS_INVALIDOS", null);
        }
        log.error("Error de integridad no esperado", e);
        return error(HttpStatus.CONFLICT, "No se pudo guardar por un conflicto con otros datos.", "CONFLICTO", null);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, Object>> baseDeDatos(DataAccessException e) {
        return ErrorDeBase.mensaje(e)
                .map(mensaje -> error(HttpStatus.CONFLICT, mensaje, "REGLA_DE_LA_BASE", null))
                .orElseGet(() -> inesperado(e));
    }

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<Map<String, Object>> noEncontrado(RecursoNoEncontradoException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage(), "NO_ENCONTRADO", null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> validacion(MethodArgumentNotValidException e) {
        Map<String, String> campos = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> {
            Matcher linea = CAMPO_DE_LINEA.matcher(f.getField());
            if (linea.matches()) {
                int numero = Integer.parseInt(linea.group(2)) + 1;
                campos.putIfAbsent(linea.group(1), "La línea " + numero + ": " + primeraEnMinuscula(f.getDefaultMessage()) + ".");
            } else {
                campos.putIfAbsent(f.getField(), f.getDefaultMessage());
            }
        });
        return error(HttpStatus.BAD_REQUEST, "Revisa los campos marcados", "DATOS_INVALIDOS", campos);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> jsonInvalido(HttpMessageNotReadableException e, HttpServletRequest peticion) {
        if (e.getCause() instanceof MismatchedInputException m && esEntero(m.getTargetType()) && !m.getPath().isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "Revise los campos marcados", "DATOS_INVALIDOS",
                    Map.of(campoDeEntero(m.getPath(), peticion.getRequestURI()), mensajeDeEntero(m.getPath())));
        }
        return error(HttpStatus.BAD_REQUEST, "La petición no tiene el formato esperado", "JSON_INVALIDO", null);
    }

    private static boolean esEntero(Class<?> tipo) {
        return tipo == Integer.class || tipo == int.class || tipo == Long.class || tipo == long.class || tipo == Short.class || tipo == short.class;
    }

    private static String campoDeEntero(List<JacksonException.Reference> ruta, String uri) {
        JacksonException.Reference primero = ruta.get(0);
        if (primero.getPropertyName() == null) return uri.endsWith("/conteo") ? "conteo" : "lineas";
        if (ruta.size() > 1 && ruta.get(1).getPropertyName() == null) {
            return uri.startsWith("/api/ventas") ? "lineas" : primero.getPropertyName();
        }
        return primero.getPropertyName();
    }

    private static String mensajeDeEntero(List<JacksonException.Reference> ruta) {
        for (JacksonException.Reference r : ruta) {
            if (r.getPropertyName() == null && r.getIndex() >= 0) {
                return "La línea " + (r.getIndex() + 1) + ": la cantidad tiene que ser un número entero.";
            }
        }
        return "Tiene que ser un número entero.";
    }

    @ExceptionHandler(AuthorizationDeniedException.class)
    public ResponseEntity<Map<String, Object>> sinPermiso(AuthorizationDeniedException e) {
        return error(HttpStatus.FORBIDDEN, "No tienes permiso para esta acción", "SIN_PERMISO", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> tipoInvalido(MethodArgumentTypeMismatchException e) {
        return error(HttpStatus.BAD_REQUEST, "Revisa los campos marcados", "DATOS_INVALIDOS",
                Map.of(e.getName(), "Valor no válido"));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> parametroFaltante(MissingServletRequestParameterException e) {
        return error(HttpStatus.BAD_REQUEST, "Revisa los campos marcados", "DATOS_INVALIDOS",
                Map.of(e.getParameterName(), "Obligatorio"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> inesperado(Exception e) {
        Optional<String> reglaDeLaBase = ErrorDeBase.mensaje(e);
        if (reglaDeLaBase.isPresent()) {
            return error(HttpStatus.CONFLICT, reglaDeLaBase.get(), "REGLA_DE_LA_BASE", null);
        }
        if (e instanceof ErrorResponse respuestaDeSpring) {
            return errorDeSpring(respuestaDeSpring);
        }
        log.error("Error no controlado", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error. Intenta de nuevo.", "ERROR_INTERNO", null);
    }

    private ResponseEntity<Map<String, Object>> errorDeSpring(ErrorResponse e) {
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        if (status == null || status.is5xxServerError()) {
            log.error("Error no controlado", (Exception) e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error. Intenta de nuevo.", "ERROR_INTERNO", null);
        }
        return switch (status) {
            case NOT_FOUND -> error(status, "No existe", "NO_ENCONTRADO", null);
            case METHOD_NOT_ALLOWED -> error(status, "Esta acción no está disponible en esa dirección", "METODO_NO_PERMITIDO", null);
            case UNSUPPORTED_MEDIA_TYPE -> error(status, "La petición tiene que ser JSON", "TIPO_NO_SOPORTADO", null);
            default -> error(status, "La petición no es válida", "PETICION_INVALIDA", null);
        };
    }

    private static String primeraEnMinuscula(String texto) {
        if (texto == null || texto.isEmpty()) return "dato no válido";
        return Character.toLowerCase(texto.charAt(0)) + texto.substring(1);
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String mensaje, String codigo,
                                                      Map<String, ?> campos) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("mensaje", mensaje);
        cuerpo.put("codigo", codigo);
        if (campos != null && !campos.isEmpty()) cuerpo.put("campos", campos);
        return ResponseEntity.status(status).body(cuerpo);
    }
}
